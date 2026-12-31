/*
  report_deployment: after a deploy step succeeds, send the live URL and image
  to the DevFlow backend. A JTE lifecycle hook: templates never call it.
*/
@AfterStep({ hookContext.step in ['cloud_run_deploy', 'helm_deploy'] })
void call(context) {
    // TODO: unless context.exceptionThrown, POST env.APP_URL and env.IMAGE_REF to
    //       "${config.api_url}/deployments" together with env.DEVFLOW_PROJECT_ID.
}
