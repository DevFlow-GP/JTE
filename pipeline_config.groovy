/*
  Global governance tier: applies to every DevFlow job.
  Lower tiers may add libraries (@merge) but can't change anything set here.
*/

jte {
    allow_scm_jenkinsfile = false       // app repos can't bring their own Jenkinsfile
    permissive_initialization = false   // two loaded libraries can't define the same step
}

@merge libraries {
    gcp {
        project_id = 'devflow-gp'
        project_number = '427284719599'       // gcloud projects describe devflow-gp --format='value(projectNumber)'
        region = 'europe-west1'
        deploy_account = 'devflow-deploy@devflow-gp.iam.gserviceaccount.com'
    }
}
