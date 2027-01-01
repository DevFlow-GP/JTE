/*
  report_deployment: after a deploy or delete step, tell the DevFlow backend how
  it went, so the website can show the app's address. A JTE lifecycle hook:
  templates never call it.

  It also runs when the step failed; that is how failures get reported. A build
  that fails earlier (tests, scans, push) sends nothing, because the running app
  didn't change.

  Sends:  POST <backend>/internal/deployments. The fields are the contract with
          the backend (Website/backend/app/schemas/deployment.py); change both together.
  Needs:  env.DEVFLOW_API_URL and the credential config.token_credentials_id, both
          set up by the infra repo (Ansible/roles/jenkins); env.DEVFLOW_PROJECT_ID;
          env.APP_URL and env.IMAGE_REF after a deploy.

  No parameter: the plugin would pass null. hookContext is always available.
*/
@AfterStep({ hookContext.step in ['cloud_run_deploy', 'cloud_run_delete'] })
void call() {
    // The app is already deployed or deleted, so a lost report must not fail the build.
    try {
        String apiUrl = config.api_url ?: env.DEVFLOW_API_URL
        if (!apiUrl) {
            echo 'WARNING: DEVFLOW_API_URL is not set, so DevFlow was not told about this deployment.'
            return
        }

        boolean ok = !hookContext.exceptionThrown
        boolean deploy = hookContext.step == 'cloud_run_deploy'
        Map report = [
            project_id  : env.DEVFLOW_PROJECT_ID,
            action      : deploy ? 'deploy' : 'delete',
            result      : ok ? 'success' : 'failure',
            build_number: env.BUILD_NUMBER as int,
        ]
        if (ok && deploy) {
            report.url = env.APP_URL
            report.image = env.IMAGE_REF
        }

        String file = "${pwd(tmp: true)}/deployment.json"
        writeFile file: file, text: groovy.json.JsonOutput.toJson(report)
        withCredentials([string(credentialsId: config.token_credentials_id, variable: 'DEVFLOW_TOKEN')]) {
            withEnv(["REPORT_FILE=${file}", "REPORT_URL=${apiUrl}/internal/deployments"]) {
                sh '''
                    curl -fsS --max-time 20 --retry 3 --retry-connrefused \
                        -H "Authorization: Bearer $DEVFLOW_TOKEN" \
                        -H "Content-Type: application/json" \
                        --data @"$REPORT_FILE" "$REPORT_URL"
                '''
            }
        }
        echo "Reported to DevFlow: ${report.action} ${report.result}"
    } catch (err) {
        echo "WARNING: could not report the deployment to DevFlow: ${err.message}"
    }
}
