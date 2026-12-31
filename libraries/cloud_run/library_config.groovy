// Needs the gcp library (global tier) for the login.
fields {
    required {
        region = String             // e.g. "europe-west1"
        app_account = String        // service account the apps run as; it has no permissions on purpose
    }
    optional {
        memory = String             // default: "512Mi" per instance
        cpu = String                // default: "1" per instance
        max_instances = Integer     // default: 2; limits what one app can cost
    }
}
