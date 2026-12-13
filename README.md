# Hybrid Cloud Deployment Platform

A small deployment platform. A user opens a web form, gives a Git repository and chooses **private** or **public** deployment. The platform then builds and deploys the application through a Jenkins CI/CD pipeline, and lets the user edit the firewall rules of the deployment.

"Hybrid" means one tool drives two kinds of targets:

- **Private**: your own infrastructure (here, Docker on the local machine).
- **Public**: a cloud provider, provisioned with Terraform (AWS EC2 and Lambda, Azure, GCP, Oracle modules).

> **Status in one line:** private deployment, the pipeline, the UI and the editable firewall work end to end. Public AWS (EC2 and Lambda) runs against **LocalStack**, an AWS emulator, because no real cloud account was available. Azure is validated but not applied. See [Known limitations](#16-known-limitations).

![Architecture](docs/architecture.png)

---

## Table of contents

1. [Requirements and how they are met](#1-requirements-and-how-they-are-met)
2. [Architecture](#2-architecture)
3. [Technology stack](#3-technology-stack)
4. [Repository layout](#4-repository-layout)
5. [First-time setup](#5-first-time-setup)
6. [Starting the platform each day](#6-starting-the-platform-each-day)
7. [Using the platform](#7-using-the-platform)
8. [The pipeline](#8-the-pipeline)
9. [REST API](#9-rest-api)
10. [Firewall design](#10-firewall-design)
11. [Terraform modules](#11-terraform-modules)
12. [Security notes](#12-security-notes)
13. [Testing checklist](#13-testing-checklist)
14. [Screenshots to include](#14-screenshots-to-include)
15. [Ports](#15-ports)
16. [Known limitations](#16-known-limitations)
17. [Future work](#17-future-work)
18. [Troubleshooting](#18-troubleshooting)

---

## 1. Requirements and how they are met

| Requirement | How it is met | Status |
|---|---|---|
| CI/CD pipeline with user input for private or public deployment | Jenkins pipeline with parameters, driven by a React form | Done |
| No GitHub Actions | Jenkins is the only CI/CD engine | Done |
| No direct-deployment tools (Firebase, Vercel) | The platform's own pipeline performs every build and deploy step | Done |
| Docker | Builds every app image and runs private deployments | Done |
| Jenkins | Runs in a Docker container, pipeline is a `Jenkinsfile` in its own repo | Done |
| AWS EC2 and Lambda | Terraform modules, applied by the pipeline against LocalStack | Done (emulated) |
| Azure | Terraform module (VM + network security group), validated by the pipeline | Validated only |
| GCP, Oracle | GCP module written but untested; Oracle is a design stub | Minimal |
| Kubernetes | Not implemented (listed as allowed, not required) | Not done |
| Server with editable firewall rules | Rules are edited in the UI, stored, and applied by the pipeline (`iptables` for private, security group rules for AWS) | Done |
| User chooses the hypervisor; multi-hypervisor possible | A `Vagrantfile` supports VirtualBox, Hyper-V, KVM and VMware. The pipeline accepts the choice but falls back to Docker. | Designed, not demonstrated |

---

## 2. Architecture

The diagram above shows the whole system. In words:

1. The **React UI** sends the form to the **Spring Boot API**.
2. The API validates it, stores a `Deployment` record and its firewall rules in an **H2 database**, and triggers the **Jenkins** job through its REST API using an API token. The token never reaches the browser.
3. Jenkins loads the `Jenkinsfile` from the **pipeline repository**, clones the **user's application repository** into an `app/` folder, and runs the stages.
4. The **private** path starts a Docker container and applies the firewall. The **public** path runs a Terraform module.
5. The API polls Jenkins for the build status, and the UI shows it.

### One deployment, step by step

```mermaid
sequenceDiagram
    actor U as User
    participant UI as React UI
    participant API as Spring Boot API
    participant J as Jenkins
    participant T as Docker or Terraform

    U->>UI: Fill the form, click Deploy
    UI->>API: POST /api/deployments
    API->>API: Validate, save Deployment and default firewall rule
    API->>J: buildWithParameters (API token)
    J->>J: Validate, clone app repo, prepare Dockerfile, build image
    J->>T: Deploy container and firewall (private) or terraform apply (public)
    loop every 4 seconds
        UI->>API: GET /api/deployments
        API->>J: build status
        API-->>UI: QUEUED, RUNNING, SUCCESS or FAILED
    end
    U->>UI: Click Open (private deployments)
```

---

## 3. Technology stack

| Layer | Technology | Purpose |
|---|---|---|
| Frontend | React (Vite) | Deployment form, status table, firewall editor |
| Backend | Spring Boot 4, Java 21 | REST API, validation, Jenkins client |
| Database | H2 (file mode) | Deployment history and firewall rules |
| CI/CD | Jenkins (in Docker) | Runs the pipeline |
| Containers | Docker | Builds and runs applications |
| Infrastructure as code | Terraform | Creates cloud resources from code |
| Cloud emulator | LocalStack | Stands in for AWS during development |
| VM creation | Vagrant | Hypervisor option (VirtualBox, Hyper-V, KVM, VMware) |
| Firewall | `iptables` (private), security groups (AWS) | Editable network rules |

### What the main tools do

- **Jenkins** is an automation server. It runs the stages of a pipeline described in a `Jenkinsfile`: fetch code, build, deploy.
- **Docker** packages an application and everything it needs into an image that runs the same everywhere.
- **Terraform** describes infrastructure (servers, firewalls) as code, and creates it on AWS, Azure, GCP and others from the same workflow.
- **LocalStack** imitates the AWS API on the local machine, so Terraform can create "AWS" resources without an account.
- **A hypervisor** is software that runs virtual machines (VirtualBox, Hyper-V, VMware, KVM). Vagrant creates VMs on them from a configuration file.

---

## 4. Repository layout

The project lives in three repositories.

| Repository | Contents | Used by |
|---|---|---|
| [`hybrid-cloud-platform`](https://github.com/Akash527-alt/hybrid-cloud-platform) (this one) | `platform-backend/`, `platform-ui/`, `jenkins/` (Jenkins image), documentation | You and reviewers |
| [`hybrid-platform-pipeline`](https://github.com/Akash527-alt/hybrid-platform-pipeline) | `Jenkinsfile`, `terraform/`, `vagrant/` | Jenkins |
| [`sample-app`](https://github.com/Akash527-alt/sample-app) | A demo Spring Boot application with a Dockerfile | Jenkins (default app) |

This repository:

```
hybrid-cloud-platform/
  README.md
  .gitignore
  docs/architecture.png, architecture.svg
  jenkins/Dockerfile              Jenkins image with Docker CLI and Terraform
  platform-backend/               Spring Boot API
    src/main/java/com/example/platform/
      PlatformApplication.java
      ApiController.java          REST endpoints
      DeploymentService.java      create, redeploy, status refresh
      JenkinsService.java         Jenkins REST client
      Deployment.java, FirewallRule.java     entities
      DeploymentRepository.java, FirewallRuleRepository.java
      Dtos.java                   request records and validation rules
      CorsConfig.java
    src/main/resources/application.properties
  platform-ui/                    React app
    src/App.jsx, DeployForm.jsx, DeploymentTable.jsx, FirewallEditor.jsx, api.js
```

The pipeline repository is documented in its own README.

---

## 5. First-time setup

Written for Windows with PowerShell.

### 5.1 Prerequisites

| Tool | Notes |
|---|---|
| Docker Desktop | WSL 2 backend, must be running |
| Java 21 | For the backend |
| IntelliJ IDEA (or any IDE) | To run the backend |
| Node.js (LTS) | For the UI |
| Git | |
| Terraform | Optional on the host, because Jenkins has its own copy |

### 5.2 Build and start Jenkins

```powershell
cd jenkins
docker build -t my-jenkins .
docker run -d --name jenkins --user root -p 8080:8080 -p 50000:50000 -v jenkins_home:/var/jenkins_home -v /var/run/docker.sock:/var/run/docker.sock my-jenkins
docker exec jenkins cat /var/jenkins_home/secrets/initialAdminPassword
```

Open http://localhost:8080, paste the password, choose **Install suggested plugins**, and create an admin user. Check that Jenkins can reach Docker and Terraform:

```powershell
docker exec jenkins docker ps
docker exec jenkins terraform -version
```

The container runs as root and shares the host's Docker socket. This is acceptable for local development and is not a production setup.

### 5.3 Create the pipeline job

1. **New Item**, name `sample-app-pipeline`, type **Pipeline**.
2. Under **Pipeline** choose **Pipeline script from SCM**, SCM **Git**.
3. Repository URL: `https://github.com/Akash527-alt/hybrid-platform-pipeline.git`. Branch `*/main`. Script Path `Jenkinsfile`. Save.
4. Click **Build Now** once and let it finish (it may fail). This makes Jenkins read the pipeline's parameters. Repeat it whenever a new parameter is added to the `Jenkinsfile`.

### 5.4 Create a Jenkins API token

Click your username (top right), then **Security**, then **Add new Token**. Copy the token once, because it is not shown again.

### 5.5 Start LocalStack

LocalStack needs an auth token (a free account works). Create the container with your own token:

```powershell
docker run -d --name localstack -p 4566:4566 -e LOCALSTACK_AUTH_TOKEN=YOUR_TOKEN -v /var/run/docker.sock:/var/run/docker.sock localstack/localstack:latest
curl.exe http://localhost:4566/_localstack/health
```

Never commit the token to Git.

### 5.6 Run the backend

Open `platform-backend` in IntelliJ. In **Run, Edit Configurations**, add these environment variables to `PlatformApplication`:

```
JENKINS_USER=your_jenkins_username;JENKINS_TOKEN=your_api_token
```

Run it. It should log `Tomcat started on port 8082`.

### 5.7 Run the UI

```powershell
cd platform-ui
npm install
npm run dev
```

Open http://localhost:5173.

---

## 6. Starting the platform each day

| # | Step | Command or action |
|---|---|---|
| 1 | Docker Desktop | Open it and wait until it is running |
| 2 | Jenkins and LocalStack | `docker start jenkins localstack` |
| 3 | Backend | Run `PlatformApplication` in IntelliJ |
| 4 | UI | `cd platform-ui` then `npm run dev` |
| 5 | Open | http://localhost:5173 |

To start the containers automatically with Docker Desktop, run once:

```powershell
docker update --restart unless-stopped jenkins localstack
```

LocalStack forgets everything when it restarts. Run the public AWS deployment again to recreate its resources.

---

## 7. Using the platform

### Private deployment

1. Choose **Private** and **docker**.
2. Paste a public GitHub URL (empty uses the sample app). If it is a GitHub URL, the **Branch** list fills in, and empty means the default branch.
3. Enter the **Host port** (the port you open in the browser) and the **App port** (the port the app listens on inside its container).
4. Click **Deploy**. The status changes QUEUED, RUNNING, SUCCESS, and an **Open** link appears.

### Public deployment

Choose **Public** and a cloud. For AWS the pipeline runs `terraform apply` against LocalStack. For Azure it validates the module. The result is shown in the Jenkins console output of that build.

### Application requirements

The pipeline needs a public `https` Git repository. If the repository has no Dockerfile, the pipeline generates one:

| Found in the repository | Generated Dockerfile |
|---|---|
| `Dockerfile` | Used as it is |
| `pom.xml` | Maven build (Java 21), runs the jar. `SERVER_PORT` is set to the App port. |
| `package.json` with `react-scripts` or `vite` | Builds the app, serves the static files. `PORT` is set to the App port. |
| `package.json` with a `start` script | `npm install`, `npm start`. `PORT` is set to the App port. Next.js is built first. |
| anything else | The build stops with a message asking for a Dockerfile |

### Editing the firewall

1. Click **Firewall** on a deployment row.
2. Add, edit (then **Save**) or delete rules. A rule is a protocol, a port and an allowed source address.
3. Click **Apply (redeploy)**. The pipeline runs again with the stored rules.

Rule ports refer to the port **inside** the container (the App port), not the host port.

---

## 8. The pipeline

### Stages

| Stage | Runs for | What it does |
|---|---|---|
| Validate | all | Checks the ports and blocks reserved ones |
| Checkout | all | Loads the pipeline repo, then clones the user's repo (and branch) into `app/` |
| Prepare Dockerfile | all | Uses the repo's Dockerfile or generates one |
| Build image | all | `docker build` |
| Deploy | private | Removes any container using the host port, starts the new one |
| Health check | private | Waits 15 seconds and fails the build, with the logs, if the container has stopped |
| Firewall | private | Builds an `iptables` script from the rules and applies it in the container's network |
| Terraform | public | Initialises and validates the module. For AWS it applies (or destroys) against LocalStack. |

### Parameters

| Parameter | Meaning |
|---|---|
| `DEPLOY_TYPE` | `private` or `public` |
| `CLOUD` | `none`, `aws`, `azure`, `gcp`, `oracle` |
| `COMPUTE` | `ec2` or `lambda` (AWS) |
| `HYPERVISOR` | `docker`, `wsl2`, `virtualbox`, `hyperv`, `kvm`, `vmware` |
| `HOST_PORT` | Port on the host machine |
| `APP_PORT` | Port the application listens on in its container |
| `REPO_URL` | Application repository (empty = sample app) |
| `BRANCH` | Branch to build (empty = default branch) |
| `FIREWALL_RULES` | `protocol|port|cidr` entries separated by `;` |
| `TF_ACTION` | `apply` or `destroy` for public AWS deployments |

---

## 9. REST API

Base URL `http://localhost:8082/api`.

| Method | Path | Purpose |
|---|---|---|
| POST | `/deployments` | Create a deployment and trigger the pipeline |
| GET | `/deployments` | List deployments (status is refreshed from Jenkins) |
| GET | `/deployments/{id}` | One deployment |
| POST | `/deployments/{id}/redeploy` | Run the pipeline again with the stored settings and rules |
| GET | `/deployments/{id}/firewall` | List firewall rules |
| POST | `/deployments/{id}/firewall` | Add a rule |
| PUT | `/firewall/{ruleId}` | Edit a rule |
| DELETE | `/firewall/{ruleId}` | Delete a rule |

Example, from PowerShell:

```powershell
$body = @{ deployType = "private"; hypervisor = "docker"; hostPort = 9090; appPort = 8081 } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri http://localhost:8082/api/deployments -ContentType "application/json" -Body $body
```

---

## 10. Firewall design

- Rules are stored per deployment in the database. Each rule has a protocol (`tcp` or `udp`), a port and a source CIDR such as `0.0.0.0/0`.
- A new deployment gets one default rule that allows the App port.
- Policy is **default deny**: everything not listed is dropped.
- **Private:** the Firewall stage writes `firewall.sh` (saved as a build artifact) and runs it with `iptables` inside the network namespace of the app's container, using a short-lived helper container with the `NET_ADMIN` capability. If the rules cannot be applied, the stage is marked unstable and the app stays reachable.
- **AWS:** the same rules become `ingress` blocks of a `aws_security_group`.
- **Azure:** the same rules become network security group rules.
- Deleting every rule blocks all traffic, which is the intended result.

---

## 11. Terraform modules

| Module | Resources | Status |
|---|---|---|
| `aws-ec2` | Security group from the firewall rules, EC2 instance with a start-up script that runs a container | Applied against LocalStack |
| `aws-lambda` | IAM role, Lambda function, public function URL | Applied against LocalStack |
| `azure` | Resource group, virtual network, public IP, network security group, Linux VM | Validated only |
| `gcp` | Firewall rule, Compute Engine VM | Written, untested |
| `oracle` | Mapping of the rules to Oracle's format | Design stub |

Every module takes `firewall_rules` as an input, so the same UI rules feed all of them. AWS modules also take `use_localstack` and `localstack_endpoint`. From inside Jenkins, LocalStack is reached at `http://host.docker.internal:4566`.

Without any cloud account you can check a module:

```powershell
cd terraform\azure
terraform init -backend=false
terraform validate
```

To remove the AWS resources created by a pipeline run, start the job with `TF_ACTION=destroy` and the same cloud and compute settings.

---

## 12. Security notes

- The Jenkins token and the LocalStack token are supplied through environment variables and are never stored in the repositories.
- The browser talks only to the platform API. The API holds the Jenkins credentials.
- All values that end up in shell commands are validated twice, in the API (`Dtos.java`) and in the `Jenkinsfile`: repository URL (`https` only), branch name, ports and the firewall fields.
- CORS allows only the UI's origin (`http://localhost:5173`).
- Jenkins runs as root with the Docker socket mounted, which gives it full control of the host's Docker. Use this only on a development machine.
- Only public repositories are supported, so no repository credentials are handled.

---

## 13. Testing checklist

Tick each item after running it. Keep a screenshot of each one.

| # | Test | Expected result | Done |
|---|---|---|---|
| 1 | Private deployment of the sample app | Status SUCCESS, page opens at `localhost:<port>` | [ ] |
| 2 | Private deployment of a Node repo without a Dockerfile | Generated Dockerfile, page opens | [ ] |
| 3 | Private deployment of a React (Vite) repo without a Dockerfile | Static site served | [ ] |
| 4 | Private deployment of a Spring Boot repo without a Dockerfile | App opens (first build is slow) | [ ] |
| 5 | Branch selection | Console shows the chosen branch being cloned | [ ] |
| 6 | Two deployments on different host ports | Both containers run side by side (`docker ps`) | [ ] |
| 7 | App that crashes at start (for example one that needs a database) | Build FAILED with the container's log in the console | [ ] |
| 8 | Edit a firewall rule, click Apply | New build, `firewall.sh` artifact contains the rule | [ ] |
| 9 | Public, aws, lambda | `Apply complete`, function URL answers | [ ] |
| 10 | Public, aws, ec2 | `Apply complete`, instance and security group visible in LocalStack | [ ] |
| 11 | Public, azure | Terraform stage `Success! The configuration is valid` | [ ] |
| 12 | Invalid input (port 80, reserved port 8080) | Rejected by the API or the Validate stage | [ ] |

Public repositories that are handy for tests 2 to 4:

| Type | Repository | App port |
|---|---|---|
| Node (Express) | https://github.com/heroku/node-js-getting-started | 3000 |
| React (Vite) | https://github.com/SafdarJamal/vite-template-react | 3000 |
| Spring Boot | https://github.com/spring-projects/spring-petclinic | 8080 |

To check the AWS emulation:

```powershell
docker exec localstack awslocal ec2 describe-instances --region ap-south-1
docker exec localstack awslocal ec2 describe-security-groups --region ap-south-1
```

---

## 14. Screenshots to include

Save them in `docs/screenshots/`.

1. The UI: the deployment form and the table with several deployments
2. The firewall editor with a few rules
3. Jenkins stage view for a private build (all stages)
4. Jenkins console output of the Prepare Dockerfile stage (generated Dockerfile)
5. A deployed application open in the browser
6. The `firewall.sh` build artifact
7. The Terraform stage of a public AWS build, ending with `Apply complete`
8. `awslocal` output showing the EC2 instance and the security group rule
9. The Lambda function responding
10. `terraform validate` success for the Azure module
11. `docker ps` showing Jenkins, LocalStack and the deployed apps

---

## 15. Ports

| Port | Used by |
|---|---|
| 8080 | Jenkins |
| 50000 | Jenkins agents |
| 4566 | LocalStack |
| 8082 | Platform API |
| 5173 | React UI (development) |
| 9090 and up | Deployed applications (host ports) |

Ports 8080, 8082, 5173 and 50000 are rejected as deployment host ports.

---

## 16. Known limitations

| Area | Limitation |
|---|---|
| Public cloud | AWS runs on **LocalStack**, an emulator, not on a real AWS account. The EC2 instance is a mock, and no application runs on it. The Lambda function is a demo "hello" function, not the user's application. |
| Azure | The module is validated by Terraform, never applied. Azure for Students could not verify the college, and RuPay cards are not accepted for the free trial. |
| GCP, Oracle | GCP is untested. Oracle is a design stub. |
| Hypervisors | Only Docker runs. The Vagrantfile for VirtualBox, Hyper-V, KVM and VMware is written but was not run, and the pipeline falls back to Docker. The development machine runs Windows Home, which has no Hyper-V. |
| Kubernetes | Not implemented. |
| Private deployment | The "private server" is the same machine that runs the platform. |
| Applications | Public Git repositories only. Apps that need a database or environment variables are not supported. Monorepos with several services are not detected. Gradle and Python projects need their own Dockerfile. |
| Firewall | On Docker Desktop, incoming traffic is address-translated, so the allowed source address is not enforced reliably. Port rules work. |
| Status | The UI shows build status, but not the application URL for public deployments. There is no Destroy button in the UI. |
| Security | Jenkins runs as root with the Docker socket mounted. |

---

## 17. Future work

- A real AWS account: push the application image to a registry, and let an EC2 instance pull and run it, with the public URL shown in the UI.
- Run one hypervisor live (VirtualBox through a Jenkins agent on the host) and pick it in the UI.
- Live Azure deployment once an account is available.
- Environment variables and an optional database container for the deployed application.
- A Destroy button and a live-URL column in the UI.
- Kubernetes as another private target.
- Private repositories, with credentials kept in Jenkins.

---

## 18. Troubleshooting

| Problem | Cause and fix |
|---|---|
| `port is already allocated` | Another container uses that host port. Choose another port, or remove the old container. |
| `illegal choice` for a parameter | Jenkins has not read the new parameter yet. Click **Build Now** once. |
| Build is green but the old app still shows | An earlier build failed and the old container kept running. Check the build's status and console. |
| `couldn't find remote ref refs/heads/main` | The repository's default branch has another name. Leave Branch empty, or pick it from the list. |
| Backend shows status ERROR | It could not reach Jenkins. Check `JENKINS_USER`, `JENKINS_TOKEN` and that Jenkins is running. |
| UI says it cannot reach the backend | Start the backend and check that it is on port 8082. |
| PowerShell `curl` rejects JSON | PowerShell mangles quotes. Use `Invoke-RestMethod` as shown in the API section. |
| Terraform in Jenkins: connection refused | LocalStack is not running. `docker start localstack`. |
| `EntityAlreadyExists` in Terraform | The resource was created by hand earlier. Destroy it, or restart LocalStack. |
| AWS resources appear empty in `awslocal` | The commands default to another region. Add `--region ap-south-1`. |
| Terraform: "Value for undeclared variable" warning | Harmless. The pipeline passes the same input to every module. |
