# DevFlow pipelines

The Jenkins pipelines that build, check and deploy the apps of DevFlow's users. They use the
[Jenkins Templating Engine](https://plugins.jenkins.io/templating-engine/) (JTE): the template says
**what** happens in which order, and libraries say **how**.

Users never write a pipeline, and a `Jenkinsfile` in their repo is ignored.

- [What a build does](#what-a-build-does)
- [Parameters](#parameters)
- [Folders](#folders)
- [Libraries](#libraries)
- [Reporting to DevFlow](#reporting-to-devflow)
- [Security rules](#security-rules)
- [Change a pipeline](#change-a-pipeline)
- [Not used yet](#not-used-yet)

## What a build does

The template is [`pipeline_templates/user_apps/Jenkinsfile`](pipeline_templates/user_apps/Jenkinsfile):

| Stage | What happens | Stops the build when |
|---|---|---|
| Checkout | Clones the repo and branch | The repo or branch can't be read |
| Lint | `ruff`, with the repo's own rules if it has any (Python) | Ruff finds a problem. Without own rules, only errors that would break the app count |
| Build | Installs the dependencies with uv, Poetry, Pipenv or pip (Python) | Something can't be installed |
| Test | `pytest` (Python) | A test fails. Without tests, the stage is marked as skipped |
| Security Scan | Gitleaks (secrets in the git history), Semgrep (risky code), Trivy (dependencies, configuration, licenses) | Secrets, Semgrep errors, high or critical findings that have a fix, or a forbidden license |
| Package | Builds the image, scans it with Trivy, starts the app once, then pushes the image to Artifact Registry | The image scan fails, or the app stops right after starting |
| Deploy | Deploys to Cloud Run as `app-<APP_NAME>` | The new version doesn't start. The previous one stays online |

For "Custom Dockerfile" projects, Lint, Build and Test do nothing: the Dockerfile does that work.

**Delete.** With `ACTION=delete`, the build does only one thing: it deletes the app's Cloud Run
service, then all of its images. Anything that's already gone counts as deleted, so a delete can
safely be run again.

## Parameters

The DevFlow backend creates one job per project, `user-apps/<pipeline>/<app name>`, and sends these.
They are a contract with `Website/backend/app/services/jenkins_jobs.py`, so change both together.

| Parameter | Meaning |
|---|---|
| `ACTION` | `deploy` (default) or `delete` |
| `GIT_REPO_URL`, `GIT_BRANCH` | What to build |
| `GIT_CREDENTIALS_ID` | Jenkins credential for a private repo. Empty for a public one |
| `APP_NAME` | Names the image and the Cloud Run service. At most 45 characters |
| `DEVFLOW_PROJECT_ID` | The project, for the report back to DevFlow |
| `START_COMMAND` | Optional. Otherwise the `web:` line of the `Procfile`, `main.py`, `app.py`, or the only `.py` file |
| `PORT` | Optional, 8000 by default. The app also gets it as `$PORT` |

Start builds and deletes on the website, not with "Build with Parameters" in Jenkins: that leaves
`DEVFLOW_PROJECT_ID` empty, so DevFlow isn't told what happened.

## Folders

| Path | What it is |
|---|---|
| `pipeline_config.groovy` | Settings for every job: the Google project, and that repos can't bring their own `Jenkinsfile` |
| `pipeline_templates/user_apps/` | The template, and the settings every user app shares: scan rules, Cloud Run memory and instances |
| `pipeline_templates/user_apps/<pipeline>/` | Which libraries that pipeline adds |
| `libraries/<name>/steps/` | One file per step. The comment at the top explains it |
| `libraries/<name>/resources/` | Files a step uses, such as the default Python Dockerfile and the scan rules |
| `scripts/update-semgrep-rules.sh` | Downloads newer Semgrep rules. Builds only use the copy in this repo |

Each Jenkins folder loads the config file of the same level: `user-apps`, then `user-apps/python`.

| Pipeline | Libraries | Works |
|---|---|---|
| `python` | `python`, `docker` | Yes. Uses a default Dockerfile if the repo has none |
| `dockerfile` | `docker` | Yes, for any language |
| `node` | `npm`, `buildpacks` | Not yet |
| `go` | `golang`, `buildpacks` | Not yet |

## Libraries

| Library | What it does |
|---|---|
| `git` | Clones the repo |
| `python` | Lint, install, test, and the default Dockerfile |
| `gitleaks`, `semgrep`, `trivy` | The security scans |
| `docker` | Builds the image, checks that the app starts, pushes the image |
| `gcp` | Logs in to Google and Artifact Registry, without a key file |
| `cloud_run` | Deploys and deletes the app |
| `devflow_api` | Marks the stages for the website, and reports deploys |

**When a scan is wrong**, the app's own repo can make an exception:

| Scan | Exception |
|---|---|
| Gitleaks | The finding's fingerprint in `.gitleaksignore`. Replace a real secret first |
| Semgrep | `# nosemgrep: <rule id>` on the line, or the path in `.semgrepignore` |
| Trivy | The finding in `.trivyignore` or `.trivyignore.yaml` |

## Reporting to DevFlow

`report_deployment` runs by itself after every deploy and delete, also when it failed. It sends the
result, and after a successful deploy the app's address, to the backend's
`POST /internal/deployments`. A build that stops earlier sends nothing, because the running app
didn't change.

It needs the variable `DEVFLOW_API_URL` and the credential `devflow-api-token`, which the
[infra repo](https://github.com/DevFlow-GP/infra) sets up in Jenkins. If the report can't be sent,
the log shows a warning and the build still passes.

The website also depends on two other things here: it reads the line `[DevFlow] Stage skipped: …`
from the log, and it lists every `devflow_stage` of the template on the New Project form.

## Security rules

Users' code runs in the build pod, so:

- Log in to Google only after the user's code has finished, and only around the step that needs it:
  `artifact_registry_login('user-apps') { push_image() }`.
- Never put a parameter directly into a shell command. Pass it through `withEnv`, as
  `cloud_run_deploy` does.
- Never print a token.

Google accepts a login only from jobs in the `user-apps` folder.
[How it works](https://github.com/DevFlow-GP/infra#how-jenkins-logs-in-to-google).

## Change a pipeline

Jenkins reads this repo at the start of every build, so **a push to `main` changes the live pipeline
straight away**. Test on a branch first:

1. Push your branch.
2. In the infra repo, run the playbook on your **local** cluster with
   `-e jenkins_jte_branch=<your branch>`.
3. Build an app whose name starts with `local-` on your local website. Local builds deploy to the
   same Google project as the real ones.
4. Merge into `main`, then run the local playbook again without the option.

The tools in the build pod (Trivy, Gitleaks, Semgrep, gcloud) come from `jenkins-agent/` in the
infra repo.

## Not used yet

These parts are only outlines, and no job runs them:

| Part | Status |
|---|---|
| `npm`, `golang` and `buildpacks` libraries | Planned, for the Node.js and Go pipelines |
| `report_scan_results`, and the live updates in `devflow_stage` | Planned, to show scan results and stages on the website |
| `gcp_secret` | Planned, for secrets in users' apps |
| `platform_services`, `terraform` and `ansible` templates; `helm`, `terraform`, `ansible` and `change_detection` libraries | Not used: Jenkins only builds users' apps. We deploy DevFlow itself from our own computers, with the infra repo |
| `dockerhub` library | Replaced by Artifact Registry |
| `Dockerfile` and `docker-compose.yaml` | The old way to run Jenkins locally. Replaced by the infra repo |
