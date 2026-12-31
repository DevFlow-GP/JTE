fields {
    required {
        project_id = String
        project_number = String     // gcloud projects describe <project_id> --format='value(projectNumber)'
        region = String             // e.g. "europe-west1"
        deploy_account = String     // service account the pipelines act as
    }
}
