package com.example.platform;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api")
public class ApiController {

    private final DeploymentService service;
    private final DeploymentRepository deployments;
    private final FirewallRuleRepository rules;

    public ApiController(DeploymentService service, DeploymentRepository deployments, FirewallRuleRepository rules) {
        this.service = service;
        this.deployments = deployments;
        this.rules = rules;
    }

    // ---------- deployments ----------

    @PostMapping("/deployments")
    @ResponseStatus(HttpStatus.CREATED)
    public Deployment create(@Valid @RequestBody Dtos.DeployRequest request) {
        return service.create(request);
    }

    @GetMapping("/deployments")
    public List<Deployment> list() {
        return service.list();
    }

    @GetMapping("/deployments/{id}")
    public Deployment get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping("/deployments/{id}/redeploy")
    public Deployment redeploy(@PathVariable Long id) {
        return service.redeploy(id);
    }

    // ---------- firewall rules ----------

    @GetMapping("/deployments/{id}/firewall")
    public List<FirewallRule> listRules(@PathVariable Long id) {
        requireDeployment(id);
        return rules.findByDeploymentId(id);
    }

    @PostMapping("/deployments/{id}/firewall")
    @ResponseStatus(HttpStatus.CREATED)
    public FirewallRule addRule(@PathVariable Long id, @Valid @RequestBody Dtos.RuleRequest req) {
        requireDeployment(id);
        FirewallRule rule = new FirewallRule();
        rule.deploymentId = id;
        copy(req, rule);
        return rules.save(rule);
    }

    @PutMapping("/firewall/{ruleId}")
    public FirewallRule updateRule(@PathVariable Long ruleId, @Valid @RequestBody Dtos.RuleRequest req) {
        FirewallRule rule = rules.findById(ruleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Rule not found"));
        copy(req, rule);
        return rules.save(rule);
    }

    @DeleteMapping("/firewall/{ruleId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteRule(@PathVariable Long ruleId) {
        rules.deleteById(ruleId);
    }

    private void requireDeployment(Long id) {
        if (!deployments.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Deployment not found");
        }
    }

    private void copy(Dtos.RuleRequest req, FirewallRule rule) {
        rule.protocol = req.protocol();
        rule.port = req.port();
        rule.sourceCidr = req.sourceCidr();
        rule.description = req.description();
    }
}
