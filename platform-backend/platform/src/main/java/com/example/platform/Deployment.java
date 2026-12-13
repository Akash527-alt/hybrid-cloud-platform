package com.example.platform;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
public class Deployment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    public String repoUrl;
    public String branch;       // empty = default branch of the repo
    public String deployType;   // private | public
    public String cloud;        // none | aws | azure | gcp | oracle
    public String compute;      // ec2 | lambda
    public String hypervisor;   // docker | wsl2 | virtualbox | hyperv | kvm | vmware
    public Integer hostPort;
    public Integer appPort;     // port the app listens on inside its container
    public String status;       // QUEUED | RUNNING | SUCCESS | FAILED | CANCELLED | ERROR
    public Long queueId;
    public Integer jenkinsBuild;
    public Instant createdAt = Instant.now();
}