package com.example.platform;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class DeploymentService {

    private static final Set<String> FINAL_STATES = Set.of("SUCCESS", "FAILED", "CANCELLED", "ERROR");

    private final DeploymentRepository deployments;
    private final FirewallRuleRepository rules;
    private final JenkinsService jenkins;

    public DeploymentService(DeploymentRepository deployments, FirewallRuleRepository rules, JenkinsService jenkins) {
        this.deployments = deployments;
        this.rules = rules;
        this.jenkins = jenkins;
    }

    public Deployment create(Dtos.DeployRequest r) {
        Deployment d = new Deployment();
        d.repoUrl = r.repoUrl() == null ? "" : r.repoUrl();
        d.branch = r.branch() == null ? "" : r.branch();
        d.deployType = r.deployType() == null ? "private" : r.deployType();
        d.cloud = "private".equals(d.deployType) ? "none" : (r.cloud() == null ? "azure" : r.cloud());
        d.compute = r.compute() == null ? "ec2" : r.compute();
        d.hypervisor = r.hypervisor() == null ? "docker" : r.hypervisor();
        d.hostPort = r.hostPort() == null ? 9090 : r.hostPort();
        d.appPort = r.appPort() == null ? 8081 : r.appPort();
        d.status = "QUEUED";
        d = deployments.save(d);

        // default firewall rule: allow the app port (inside the container the app listens on 8081)
        FirewallRule rule = new FirewallRule();
        rule.deploymentId = d.id;
        rule.protocol = "tcp";
        rule.port = d.appPort;
        rule.sourceCidr = "0.0.0.0/0";
        rule.description = "Application port";
        rules.save(rule);

        return trigger(d);
    }

    /** Runs the pipeline again with the current settings and firewall rules. */
    public Deployment redeploy(Long id) {
        Deployment d = get(id);
        d.status = "QUEUED";
        d.queueId = null;
        d.jenkinsBuild = null;
        return trigger(d);
    }

    private Deployment trigger(Deployment d) {
        String ruleString = rules.findByDeploymentId(d.id).stream()
                .map(r -> r.protocol + "|" + r.port + "|" + r.sourceCidr)
                .collect(Collectors.joining(";"));

        Map<String, String> params = new LinkedHashMap<>();
        params.put("DEPLOY_TYPE", d.deployType);
        params.put("CLOUD", d.cloud);
        params.put("COMPUTE", d.compute);
        params.put("HYPERVISOR", d.hypervisor);
        params.put("HOST_PORT", String.valueOf(d.hostPort));
        params.put("APP_PORT", String.valueOf(d.appPort == null ? 8081 : d.appPort));
        params.put("REPO_URL", d.repoUrl);
        params.put("BRANCH", d.branch == null ? "" : d.branch);
        params.put("FIREWALL_RULES", ruleString);

        try {
            d.queueId = jenkins.trigger(params);
        } catch (RestClientException | NullPointerException | NumberFormatException e) {
            d.status = "ERROR";
        }
        return deployments.save(d);
    }

    public List<Deployment> list() {
        List<Deployment> all = deployments.findAllByOrderByIdDesc();
        all.forEach(this::refresh);
        return all;
    }

    public Deployment get(Long id) {
        Deployment d = deployments.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Deployment not found"));
        refresh(d);
        return d;
    }

    /** Asks Jenkins what happened to the build and updates our record. */
    private void refresh(Deployment d) {
        if (FINAL_STATES.contains(d.status)) return;
        String before = d.status + "/" + d.jenkinsBuild;
        try {
            if (d.jenkinsBuild == null && d.queueId != null) {
                Map<String, Object> q = jenkins.get("/queue/item/" + d.queueId + "/api/json");
                if (q.get("executable") instanceof Map<?, ?> exe && exe.get("number") instanceof Number n) {
                    d.jenkinsBuild = n.intValue();
                    d.status = "RUNNING";
                } else if (Boolean.TRUE.equals(q.get("cancelled"))) {
                    d.status = "CANCELLED";
                } else {
                    d.status = "QUEUED";
                }
            }
            if (d.jenkinsBuild != null) {
                Map<String, Object> b = jenkins.get("/job/" + jenkins.job() + "/" + d.jenkinsBuild + "/api/json");
                if (Boolean.TRUE.equals(b.get("building"))) {
                    d.status = "RUNNING";
                } else if (b.get("result") != null) {
                    d.status = "SUCCESS".equals(b.get("result")) ? "SUCCESS" : "FAILED";
                }
            }
        } catch (RestClientException e) {
            return; // Jenkins unreachable right now: keep the last known status
        }
        if (!before.equals(d.status + "/" + d.jenkinsBuild)) {
            deployments.save(d);
        }
    }
}
