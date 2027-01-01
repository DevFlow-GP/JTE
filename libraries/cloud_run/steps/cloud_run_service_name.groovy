/*
  cloud_run_service_name: the Cloud Run service name of an app. Deploy and
  delete both use it, so they always mean the same service.

  Cloud Run names must start with a letter and have at most 49 characters.
  DevFlow's app names may start with a digit, so every service gets a prefix.
*/
String call(String app) {
    if (!app) {
        error 'cloud_run_service_name: APP_NAME job parameter is missing.'
    }
    String name = "app-${app}"
    if (name.length() > 49) {
        error "cloud_run_service_name: the app name '${app}' is too long for Cloud Run. Use at most 45 characters."
    }
    return name
}
