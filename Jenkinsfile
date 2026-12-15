pipeline {
  agent {
    docker {
      image 'mcr.microsoft.com/playwright:v1.65.2-noble'
      args '-u root'
    }
  }

  options {
    disableConcurrentBuilds(abortPrevious: true)
  }

  stages {
    stage('Setup Toolchain') {
      steps {
        sh '''
          set -e
          if ! command -v java >/dev/null 2>&1; then
            apt-get update -qq && apt-get install -y -qq openjdk-21-jdk-headless >/dev/null
          fi
          if ! command -v pnpm >/dev/null 2>&1; then
            npm install -g pnpm@11.25.0
          fi
          node -v
          pnpm -v
          java -version
        '''
      }
    }

    stage('Install Dependencies') {
      steps {
        sh 'pnpm install --frozen-lockfile'
        sh 'pnpm --filter @fleetpulse/e2e exec playwright install chromium'
      }
    }

    stage('Build, Lint, Typecheck & Test') {
      steps {
        sh 'pnpm turbo run build lint check-types test --env-mode=loose --concurrency=2'
      }
    }

    stage('SonarQube') {
      when {
        anyOf {
          branch 'main'
          changeRequest()
        }
      }
      steps {
        script {
          try {
            withCredentials([string(credentialsId: 'sonar_token', variable: 'SONAR_TOKEN')]) {
              sh '''
                SONAR_URL="${SONAR_HOST_URL:-https://sonarcloud.io}"
                PR_ARGS=""
                if [ -n "${CHANGE_ID:-}" ] && [ -n "${CHANGE_TARGET:-}" ]; then
                  git fetch --no-tags --depth=1 origin "${CHANGE_TARGET}:${CHANGE_TARGET}" || true
                  PR_ARGS="-Dsonar.pullrequest.key=${CHANGE_ID} -Dsonar.pullrequest.branch=${CHANGE_BRANCH} -Dsonar.pullrequest.base=${CHANGE_TARGET}"
                fi
                npx -y @sonar/scan \
                  -Dsonar.host.url="$SONAR_URL" \
                  $PR_ARGS
              '''
            }
          } catch (Exception e) {
            if (e.getMessage()?.contains('sonar_token')) {
              echo "SonarQube skipped: create Secret Text credential 'sonar_token' in Jenkins to enable"
            } else {
              throw e
            }
          }
        }
      }
    }
  }

  post {
    always {
      archiveArtifacts artifacts: 'apps/e2e/playwright-report/**, apps/backend/**/build/reports/**', allowEmptyArchive: true
    }
  }
}
