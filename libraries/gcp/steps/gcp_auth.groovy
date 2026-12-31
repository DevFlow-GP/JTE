/*
  gcp_auth: log in to Google Cloud for the steps inside the block only.

      gcp_auth {
          sh 'gcloud run deploy ...'
      }

  There is no key file. Jenkins signs a token saying which job this is, and Google
  exchanges it for temporary access to config.deploy_account (Workload Identity
  Federation). Google only accepts jobs in the user-apps folder.

  Needs: the credential "gcp-deploy" and env.GCP_PROVIDER, both set up by the infra
         repo (Ansible/roles/jenkins).
  Keep the block small and never run the user's own code inside it.
*/
void call(Closure body) {
    String dir = "${pwd(tmp: true)}/gcp"
    String provider = "projects/${config.project_number}/locations/global/workloadIdentityPools/jenkins/providers/${env.GCP_PROVIDER}"

    withCredentials([file(credentialsId: 'gcp-deploy', variable: 'GCP_TOKEN_FILE')]) {
        withEnv(["GCP_DIR=${dir}", "CLOUDSDK_CONFIG=${dir}/gcloud", "CLOUDSDK_CORE_PROJECT=${config.project_id}"]) {
            try {
                // Tells gcloud where the token is and what to exchange it for. Not secret.
                writeFile file: "${dir}/login.json", text: """{
  "type": "external_account",
  "audience": "//iam.googleapis.com/${provider}",
  "subject_token_type": "urn:ietf:params:oauth:token-type:jwt",
  "token_url": "https://sts.googleapis.com/v1/token",
  "service_account_impersonation_url": "https://iamcredentials.googleapis.com/v1/projects/-/serviceAccounts/${config.deploy_account}:generateAccessToken",
  "credential_source": {"file": "${dir}/token"}
}"""
                sh 'cp "$GCP_TOKEN_FILE" "$GCP_DIR/token" && gcloud auth login --brief --quiet --cred-file="$GCP_DIR/login.json"'
                body()
            } finally {
                sh 'rm -rf "$GCP_DIR"'
            }
        }
    }
}
