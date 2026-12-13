package com.example.platform;

import jakarta.persistence.*;

@Entity
public class FirewallRule {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    public Long deploymentId;
    public String protocol;     // tcp | udp
    public Integer port;
    public String sourceCidr;   // e.g. 0.0.0.0/0
    public String description;
}
