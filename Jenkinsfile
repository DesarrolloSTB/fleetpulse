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
                npx -y @sonar/scan \
                  -Dsonar.projectKey=sampedro2002_fleetpulse \
                  -Dsonar.organization=sampedro2002 \
                  -Dsonar.host.url="$SONAR_URL" \
                  -Dsonar.sources=apps,packages \
                  -Dsonar.exclusions="**/node_modules/**,**/dist/**,**/build/**,**/*.test.*,**/*.spec.*" \
                  -Dsonar.coverage.jacoco.xmlReportPaths="apps/backend/services/*/build/reports/jacoco/test/jacocoTestReport.xml,apps/backend/libs/*/build/reports/jacoco/test/jacocoTestReport.xml" \
                  -Dsonar.qualitygate.wait=true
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
