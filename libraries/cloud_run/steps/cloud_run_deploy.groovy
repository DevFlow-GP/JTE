/*
  cloud_run_deploy: run env.IMAGE_REF as a public Cloud Run service, one per app.
  Cloud Run pulls the image from Artifact Registry itself. If the new version
  doesn't start, this step fails and the previous version keeps serving.

  Needs:  env.IMAGE_REF, already pushed (push_image); env.APP_NAME;
          job parameter PORT (default 8000), the port the app listens on.
          Cloud Run also gives it to the app as $PORT.
  Sets:   env.APP_URL = the app's public address (read by report_deployment)
*/
void call() {
    if (!env.IMAGE_REF) {
        error 'cloud_run_deploy: env.IMAGE_REF is not set, run build_image and push_image first.'
    }
    String service = cloud_run_service_name(env.APP_NAME)

    // Values go through the environment, not the command line, so none of
    // them can break the shell.
    List<String> settings = [
        "RUN_SERVICE=${service}",
        "RUN_IMAGE=${env.IMAGE_REF}",
        "RUN_REGION=${config.region}",
        "RUN_ACCOUNT=${config.app_account}",
        "RUN_PORT=${params.PORT ?: '8000'}",
        "RUN_MEMORY=${config.memory ?: '512Mi'}",
        "RUN_CPU=${config.cpu ?: '1'}",
        "RUN_MAX_INSTANCES=${config.max_instances ?: 2}",
    ]

    gcp_auth {
        withEnv(settings) {
            sh '''
                gcloud run deploy "$RUN_SERVICE" \
                    --image "$RUN_IMAGE" \
                    --region "$RUN_REGION" \
                    --service-account "$RUN_ACCOUNT" \
                    --port "$RUN_PORT" \
                    --memory "$RUN_MEMORY" \
                    --cpu "$RUN_CPU" \
                    --max-instances "$RUN_MAX_INSTANCES" \
                    --allow-unauthenticated \
                    --quiet
            '''
            env.APP_URL = sh(
                script: 'gcloud run services describe "$RUN_SERVICE" --region "$RUN_REGION" --format "value(status.url)"',
                returnStdout: true
            ).trim()
        }
    }
    // The DevFlow build page can read this line from the console log, like
    // "Stage skipped" (until report_deployment sends it).
    echo "[DevFlow] App URL: ${env.APP_URL}"
}
