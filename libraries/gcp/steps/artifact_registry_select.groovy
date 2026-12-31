/*
  artifact_registry_select: choose the Artifact Registry repo that images are
  named after. No login, so build_image and trivy_image_scan can run before
  Jenkins has any access to Google:

      artifact_registry_select('user-apps')
      build_image()
      trivy_image_scan()
      artifact_registry_login('user-apps') { push_image() }

  Sets: env.REGISTRY = "<region>-docker.pkg.dev/<project_id>/<repo>"
*/
void call(String repo) {
    env.REGISTRY = "${config.region}-docker.pkg.dev/${config.project_id}/${repo}"
}
