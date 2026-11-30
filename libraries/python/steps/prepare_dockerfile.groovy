/*
  prepare_dockerfile (Python): the default Dockerfile for Python apps that
  don't have their own (resources/Dockerfile), written to the workspace's
  tmp dir, plus the build args build_image passes to it.

    PYTHON_VERSION   .python-version, else config.python_version, else 3.12
    PACKAGE_MANAGER  env.PYTHON_PACKAGE_MANAGER (install_dependencies)
    START_COMMAND    job parameter START_COMMAND (the project's "Start command"
                     in DevFlow), else the Procfile's web: line, else
                     "python main.py" / "python app.py", else the repo's only
                     .py file at the top level
    PORT             job parameter PORT, else 8000

  Returns: [file: <Dockerfile path>, args: [NAME: value, ...]]
*/
Map call() {
    String file = "${pwd(tmp: true)}/python.Dockerfile"
    writeFile file: file, text: resource('Dockerfile')

    return [
        file: file,
        args: [
            PYTHON_VERSION : python_version(),
            PACKAGE_MANAGER: env.PYTHON_PACKAGE_MANAGER ?: 'pip',
            START_COMMAND  : start_command(),
            PORT           : params.PORT ?: '8000',
        ]
    ]
}

String python_version() {
    if (fileExists('.python-version')) {
        List<String> lines = readFile('.python-version').trim().readLines()
        String version = lines ? lines[0].trim() : ''
        if (version ==~ /3\.\d+(\.\d+)?/) {
            return version
        }
        echo "WARNING: ignoring .python-version '${version}': expected e.g. 3.12 or 3.12.4."
    }
    return config.python_version ?: '3.12'
}

String start_command() {
    if (params.START_COMMAND) {
        return params.START_COMMAND
    }
    if (fileExists('Procfile')) {
        for (String line : readFile('Procfile').readLines()) {
            if (line.startsWith('web:')) {
                return line.substring(4).trim()
            }
        }
    }
    for (String entry : ['main.py', 'app.py']) {
        if (fileExists(entry)) {
            echo "No START_COMMAND given; starting the app with 'python ${entry}'."
            return "python ${entry}"
        }
    }
    // A one-file app, whatever the file is called.
    List<String> scripts = sh(
        script: "find . -maxdepth 1 -type f -name '*.py' ! -name setup.py ! -name conftest.py | sed 's|^\\./||'",
        returnStdout: true
    ).trim().readLines()
    if (scripts.size() == 1) {
        echo "No START_COMMAND given; starting the app with 'python ${scripts[0]}' (the repo's only .py file)."
        return "python ${scripts[0]}"
    }
    error "Don't know how to start this app. Set its Start command in the project's settings on DevFlow " +
          "(e.g. \"python server.py\" or \"uvicorn main:app --host 0.0.0.0 --port \$PORT\"), " +
          "or add a Procfile with a web: line, or name the entry file main.py or app.py."
}
