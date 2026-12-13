package com.example.platform;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface FirewallRuleRepository extends JpaRepository<FirewallRule, Long> {
    List<FirewallRule> findByDeploymentId(Long deploymentId);
}
