/*
  cloud_run_delete: take an app offline. Deletes its Cloud Run service, then
  all of its images. The service goes first, so a running app never points to a
  missing image. Anything already gone counts as deleted, so a half-finished
  delete can simply be run again.

  Needs:  env.APP_NAME; the gcp library. The deploy account needs
          roles/artifactregistry.repoAdmin on the registry to delete images.
*/
void call() {
    String service = cloud_run_service_name(env.APP_NAME)   // also stops here if APP_NAME is empty
    artifact_registry_select('user-apps')

    gcp_auth {
        withEnv([
            "RUN_SERVICE=${service}",
            "RUN_REGION=${config.region}",
            "APP_IMAGES=${env.REGISTRY}/${env.APP_NAME}",
        ]) {
            // No tag on APP_IMAGES: every version of this one app is deleted.
            sh '''
                set -eu
                found=$(gcloud run services list --region "$RUN_REGION" \
                    --filter "metadata.name=$RUN_SERVICE" --format "value(metadata.name)")
                if [ -n "$found" ]; then
                    gcloud run services delete "$RUN_SERVICE" --region "$RUN_REGION" --quiet
                else
                    echo "The Cloud Run service is already gone."
                fi

                found=$(gcloud artifacts docker images list "$APP_IMAGES" --limit 1 --format "value(package)")
                if [ -n "$found" ]; then
                    gcloud artifacts docker images delete "$APP_IMAGES" --delete-tags --quiet
                else
                    echo "The images are already gone."
                fi
            '''
        }
    }
    echo "[DevFlow] Deployment deleted: ${service}"
}
