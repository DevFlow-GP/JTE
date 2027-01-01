/*
  app_start_check: start the image build_image just built (env.IMAGE_REF) and
  wait for the app to listen on its port, before push_image pushes it. When
  Cloud Run rejects an app, the reason is on a Google page users can't open;
  here the app's own output goes into the build log.

    app listens on PORT     pass
    app stops               the build fails, with the app's output
    still not listening     warning, with the app's output. Cloud Run waits
    after 30 seconds        longer than this, so a slow app may still work

  This runs the user's code: call it before artifact_registry_login.
  Needs:  env.IMAGE_REF; job parameter PORT (default 8000), also given to the
          app as $PORT, like Cloud Run does.
*/
void call() {
    if (!env.IMAGE_REF) {
        error 'app_start_check: env.IMAGE_REF is not set, run build_image first.'
    }
    String port = params.PORT ?: '8000'
    int result = 0

    withEnv(["CHECK_IMAGE=${env.IMAGE_REF}", "CHECK_PORT=${port}", 'CHECK_SECONDS=30']) {
        // Exit codes: 0 listening, 3 not listening yet, anything else: it didn't start.
        result = sh(returnStatus: true, script: '''
            set +x -eu
            show_output() {
                echo "----- output of your app -----"
                docker logs --tail 100 "$id" 2>&1 | sed 's/^/  | /'
                echo "------------------------------"
            }

            echo "Starting the app to check that it listens on port $CHECK_PORT..."
            id=$(docker create --env PORT="$CHECK_PORT" "$CHECK_IMAGE")
            trap 'docker rm --force --volumes "$id" >/dev/null 2>&1 || true' EXIT
            docker start "$id" >/dev/null

            end=$(( $(date +%s) + CHECK_SECONDS ))
            while [ "$(date +%s)" -lt "$end" ]; do
                if [ "$(docker inspect --format '{{.State.Running}}' "$id")" != true ]; then
                    show_output
                    echo "The app stopped with exit code $(docker inspect --format '{{.State.ExitCode}}' "$id")."
                    exit 1
                fi
                # The build pod shares its network with Docker, so the container's own
                # address works. -I: never import Python files from the user's repo.
                ip=$(docker inspect --format '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' "$id")
                if [ -n "$ip" ] && python3 -I -c 'import socket, sys
socket.create_connection((sys.argv[1], int(sys.argv[2])), 2).close()' "$ip" "$CHECK_PORT" 2>/dev/null; then
                    echo "The app is listening on port $CHECK_PORT."
                    exit 0
                fi
                sleep 1
            done
            show_output
            exit 3
        ''')
    }

    if (result == 3) {
        echo "WARNING: the app is running, but nothing listens on port ${port} after 30 seconds. " +
             "It must listen on 0.0.0.0 (not 127.0.0.1 or localhost) and on the project's Port. " +
             "Trying to deploy it anyway, in case it only starts slowly."
    } else if (result != 0) {
        error "The app didn't start, so it was not deployed. Its output above shows why. " +
              "A web app must keep running and listen on port ${port}."
    }
}
