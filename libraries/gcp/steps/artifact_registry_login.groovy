/*
  artifact_registry_login: let docker push to an Artifact Registry repo, for the
  steps inside the block only. Includes gcp_auth. Build before logging in, so
  the user's Dockerfile never runs while Jenkins has access to Google:

      artifact_registry_select('user-apps')
      build_image()
      trivy_image_scan()
      artifact_registry_login('user-apps') { push_image() }

  Sets: env.REGISTRY = "<region>-docker.pkg.dev/<project_id>/<repo>"
*/
void call(String repo, Closure body) {
    String host = "${config.region}-docker.pkg.dev"
    String dockerConfig = "${pwd(tmp: true)}/docker-config"
    env.REGISTRY = "${host}/${config.project_id}/${repo}"

    gcp_auth {
        withEnv(["DOCKER_CONFIG=${dockerConfig}"]) {
            try {
                sh "gcloud auth print-access-token | docker login --username oauth2accesstoken --password-stdin https://${host}"
                body()
            } finally {
                sh "rm -rf '${dockerConfig}'"
            }
        }
    }
}
