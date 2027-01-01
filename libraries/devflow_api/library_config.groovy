fields {
    required {
        token_credentials_id = String   // Jenkins secret-text credential the backend accepts
    }
    optional {
        api_url = String                // DevFlow backend base URL; default: env.DEVFLOW_API_URL, set per Jenkins
    }
}
