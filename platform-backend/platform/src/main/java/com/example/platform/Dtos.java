package com.example.platform;

import jakarta.validation.constraints.*;

public final class Dtos {
    private Dtos() {}

    public record DeployRequest(
            @Pattern(regexp = "^$|^https://[A-Za-z0-9._:/-]+$", message = "repoUrl must be empty or an https URL")
            String repoUrl,
            @Pattern(regexp = "private|public") String deployType,
            @Pattern(regexp = "none|aws|azure|gcp|oracle") String cloud,
            @Pattern(regexp = "ec2|lambda") String compute,
            @Pattern(regexp = "docker|wsl2|virtualbox|hyperv|kvm|vmware") String hypervisor,
            @Min(1024) @Max(65535) Integer hostPort,
            @Min(1) @Max(65535) Integer appPort,
            @Pattern(regexp = "^$|^[A-Za-z0-9._/][A-Za-z0-9._/-]*$", message = "invalid branch name") String branch) {}

    public record RuleRequest(
            @NotBlank @Pattern(regexp = "tcp|udp") String protocol,
            @NotNull @Min(1) @Max(65535) Integer port,
            @NotBlank @Pattern(regexp = "^[0-9./]+$", message = "sourceCidr must look like 0.0.0.0/0") String sourceCidr,
            @Size(max = 100) String description) {}
}
