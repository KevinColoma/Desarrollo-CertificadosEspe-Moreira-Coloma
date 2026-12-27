�# CI/CD del módulo de certificados

Este documento describe la integración continua configurada en `.github/` para el
repositorio `sigi-certificados` (backend Spring Boot 3 + Java 17 sobre Oracle y frontend
Angular 17 + Node 22).

## 1. Modelo de ramas

| Rama | Uso |
| :--- | :--- |
| `main` | Reservada para versiones estables de producción. Actualmente solo contiene un commit inicial vacío. La rama por defecto del repositorio en GitHub es `develop`. |
| `develop` | Rama de desarrollo e integración. Recibe el trabajo de migración local y las PR de features. |
| `prototipoH2` | Prototipo anterior congelado (plantilla base con H2). No dispara CI. |

Los pipelines de calidad y seguridad se ejecutan en `push` y `pull_request` hacia
`main` y `develop`. `prototipoH2` queda fuera de los disparadores.

> Nota: `develop` y `main` tienen historias independientes (la rama `main` se creó vacía
> a propósito). Para el primer paso de una versión a `main` usa
> `git merge --allow-unrelated-histories develop` o inicializa `main` con el commit de
> la versión; después los merges serán normales.

## 2. Workflows

### `.github/workflows/ci.yml`

- `concurrency: ci-${{ github.ref }}` con `cancel-in-progress: true`.
- `permissions: contents: read`, `FORCE_JAVASCRIPT_ACTIONS_TO_NODE24: "true"`.
- Guard de forks en los jobs que ejecutan código o servicios: los PR de forks se omiten.
- Jobs:
  1. **Pinned external references (CI)**: falla si alguna action no está fijada por SHA de
     40 hex o alguna imagen Docker de los workflows no está fijada por digest (existe un
     job equivalente en Security para cubrir también ese workflow).
  2. **Backend tests (Java 17)**: `./gradlew --no-daemon test jacocoTestReport` (90 tests
     unitarios, sin base de datos) y subida de `jacocoTestReport.xml` (7 días).
  3. **Frontend tests and build (Angular 17, Node 22)**: `npm ci`, Karma con
     `ChromeHeadlessCI --code-coverage` (278 specs), build `--configuration production`,
     artefactos de cobertura (`lcov.info`, `cobertura-coverage.xml`) y `dist` (7 días).
  4. **Static analysis and lint**: SpotBugs (backend) + `tsc --noEmit` (app y specs) +
     Angular ESLint (`npm run lint`). No se ejecuta `prettier --check` porque el código
     existente no sigue Prettier; aplicar formato masivo generaría un diff ajeno al
     proyecto, por lo que la calidad estática se cubre con tipos, ESLint y SpotBugs.
  5. **Oracle migrations and startup smoke**: servicio efímero Oracle XE 21 fijado por
     digest con healthcheck; arranca el jar con perfil `local` apuntando al Oracle
     efímero y espera `/actuator/health` en `UP`, validando Flyway V1�V3 y el contexto
     Spring. Requiere Docker y ~2 GB de RAM en el runner.

### `.github/workflows/security.yml`

Disparadores: `push`/`pull_request` a `main`/`develop`, `schedule` semanal (lunes
08:00 UTC = 03:00 America/Guayaquil) y `workflow_dispatch`.

- **Secret scan (gitleaks 8.24.2)**: descarga el binario Linux x64 verificando su SHA-256
  (`fa0500f6⬦`), ejecuta `gitleaks git . --redact` sobre el historial completo
  (`fetch-depth: 0`). Si existen `.gitleaks.toml` o `.gitleaks-baseline.json` en la raíz
  se usan automáticamente. El `.gitleaks.toml` del repositorio extiende las reglas por
  defecto con una allowlist acotada al falso positivo del fixture
  `CertificateTechnicalPdfHttpTest.java` que existe en el historial de `prototipoH2`.
  Reporte JSON como artefacto.
- **Dependency audit (npm + Trivy SBOM)**:
  - Frontend: `npm audit --omit=dev --json` + `.github/scripts/audit-npm-policy.mjs`.
    Bloquea solo vulnerabilidades corregibles dentro del rango actual
    (`fixAvailable === true` o `isSemVerMajor === false`); las que requieren un salto de
    versión mayor (hoy Angular 17 �  22) y las que no tienen corrección se reportan como
    advertencias en el resumen y en el JSON. Se ejecuta además `npm audit --json`
    informativo sin bloquear.
  - Backend: Gradle genera un SBOM CycloneDX (`cyclonedxBom`) y Trivy 0.77.0 (descargado
    con SHA-256 `c9504e6f⬦`) ejecuta `trivy sbom`. `.github/scripts/trivy-vuln-policy.mjs`
    bloquea vulnerabilidades con `FixedVersion` que no estén en la línea base
    `.github/audit-baseline/trivy-backend-baseline.json`; las que no tienen corrección y
    las incluidas en la línea base son advertencias. El resumen indica entradas de la
    línea base que ya no se detectan para depurarlas al actualizar dependencias.
  - Artefactos: reportes npm, Trivy, SBOM y resúmenes de política (14 días).
- **Semgrep SAST**: imagen `semgrep/semgrep:1.190.0` fijada por digest; reglas
  `p/security-audit`, `p/java`, `p/typescript`, `p/owasp-top-ten`; modo `--error`;
  excluye `*.spec.ts` y `backend/src/test/**`; reporte JSON como artefacto.
- **SonarCloud (opcional)**: solo si `SONAR_ENABLED` es `'true'` y existen
  `SONAR_PROJECT_KEY`/`SONAR_ORGANIZATION`; corre en push a `develop`, PR con base
  `develop` o ejecución manual desde `develop` (nunca PRs de forks). Ejecuta tests con
  cobertura y espera el quality gate (`sonar.qualitygate.wait=true`). Excluye
  `*.spec.ts` y los estilos/imágenes de plantilla en `frontend/src/assets/**`.
  El plan gratuito de SonarCloud solo permite análisis de la rama principal y PRs hacia
  ella; por eso la rama principal del proyecto en SonarCloud debe llamarse `develop`
  (si el proyecto se creó con `main`, borrar la rama corta `develop` y renombrar la rama
  principal a `develop` en Branches). El workflow envía
  `sonar.projectVersion=${{ github.sha }}` para que la definición de código nuevo
  **Previous version** (Administration �  New Code en SonarCloud) avance en cada ejecución:
  el primer análisis de la rama principal reporta la deuda histórica (bugs y
  vulnerabilidades heredadas, cobertura global) en el panel de SonarCloud y las
  ejecuciones siguientes evalúan solo los cambios del commit. La **cobertura** (no el
  análisis estático) excluye además las capas host e infraestructura sin pruebas
  unitarias: `frontend/src/app/layout/**`, `shared/**`, `core/**`,
  `app-routing.module.ts`, y en backend `config/**`, `core/controller/**`,
  `core/repository/**`, `core/dto/**`, `core/mapper/**`, `core/model/**`, los servicios
  de flujo (`administration`, `certificates`, `reception`, `requests`, `research`),
  `core/exception/**`, `utils/**`, la clase `CertificatesApplication` y el adaptador
  WSO2 `security/CustomOpaqueTokenIntrospector.java` (no se ejecuta en perfil local).
  La deuda histórica restante en SonarCloud son
  code smells de refactorización (complejidad ciclomática, constructores con muchos
  parámetros, URIs y literales duplicados en código legado); el quality gate evalúa el
  código nuevo y el análisis de bugs/vulnerabilidades sigue cubriendo todo el código.

### Imágenes de contenedor

No se publica pipeline de imágenes por ahora: el repositorio no tiene `Dockerfile.prod`
ni registro de artefactos definido, y el despliegue previsto es institucional
(Oracle + SSO WSO2). El CI produce como artefactos el `dist` del frontend y la cobertura;
el jar del backend se valida en el job de migraciones. Cuando exista un Dockerfile de
producción, se añadirá un workflow de imágenes con build, escaneo Trivy y publicación
solo en push/manual (nunca en PR).

## 3. Versiones fijadas

| Herramienta | Versión / referencia |
| :--- | :--- |
| actions/checkout | `11d5960a326750d5838078e36cf38b85af677262` (v4.4.0) |
| actions/setup-java | `cf277c60eb25467037889841efdb72551f06f6c3` (v4.9.1) |
| actions/setup-node | `49933ea5288caeca8642d1e84afbd3f7d6820020` (v4.4.0) |
| actions/upload-artifact | `ea165f8d65b6e75b540449e92b4886f43607fa02` (v4.6.2) |
| SonarSource/sonarqube-scan-action | `df8fcbf68e4d0aa897a60b23717c13dec6bfe079` (v9.0.0) |
| gitleaks | 8.24.2 (SHA-256 `fa0500f6⬦`) |
| Trivy | 0.77.0 (SHA-256 `c9504e6f⬦`) |
| Semgrep (imagen) | `semgrep/semgrep:1.190.0@sha256:7addb2e7⬦` |
| Oracle XE (servicio CI) | `gvenzl/oracle-xe:21-slim@sha256:ecdf4302⬦` |
| Gradle plugins | SpotBugs 6.5.15 (tool 4.8.6), CycloneDX 3.6.1, JaCoCo 0.8.12 |
| Node / Java | Node 22 / Temurin 17 |
| ESLint Angular | `@angular-eslint/*` 17.5.3, ESLint 8.57.0, `@typescript-eslint/*` 7.11.0 |

## 4. Variables y secretos

| Nombre | Tipo | Uso |
| :--- | :--- | :--- |
| `CI_RUNNER` | Variable (opcional) | Etiqueta o nombre de runner self-hosted. Si no existe se usa `ubuntu-latest`. |
| `SONAR_ENABLED` | Variable | `'true'` activa el job opcional de SonarCloud. |
| `SONAR_PROJECT_KEY` | Variable | Project key de SonarCloud (solo si Sonar está activo). |
| `SONAR_ORGANIZATION` | Variable | Organización de SonarCloud (solo si Sonar está activo). |
| `SONAR_TOKEN` | Secreto | Token de SonarCloud (solo si Sonar está activo). |

No se requieren secretos para CI, Gitleaks, auditoría de dependencias ni Semgrep. Las
credenciales de Oracle y la clave inicial de arranque del job `db-migrations`
(`ci_oracle_password`, `ci_app_password`, `ciLocal12345`) son datos efímeros de prueba
del servicio, no secretos reales; la base se descarta al terminar el job.

## 5. Requisitos del runner

- GitHub-hosted `ubuntu-latest` o runner self-hosted Linux con Docker (necesario para el
  servicio Oracle y el contenedor de Semgrep) y al menos ~4 GB de RAM libre.
- Herramientas de shell estándar: `bash`, `curl`, `sha256sum`, `tar`, `grep`.
- Java 17 vía `actions/setup-java` y Node 22 vía `actions/setup-node` (en self-hosted
  requieren acceso a la red para descargar JDK/Node si no están en caché).
- Chrome/Chromium para Karma en runners self-hosted (en `ubuntu-latest` viene
  preinstalado). Si Chrome está en una ruta no estándar, definir `CHROME_BIN`.
- Acceso de red a Maven Central, npm registry, GitHub Releases, `ghcr.io` (base de
  vulnerabilidades de Trivy), registro de reglas de Semgrep y Docker Hub/GHCR para las
  imágenes de servicio.
- Si se usa self-hosted sin Docker, hay que omitir `db-migrations` y `semgrep` (o
  instalar Docker); el resto de jobs funciona sin contenedores.

## 6. Política de vulnerabilidades

- **Corregible dentro del rango actual / con `FixedVersion` fuera de línea base**:
  bloquea el pipeline.
- **Corregible solo con salto de versión mayor (npm)**: advertencia en el resumen y en el
  JSON (Angular 17 está fijado por la institución; revisar antes de producción).
- **Sin corrección disponible**: advertencia en resumen y artefacto; no bloquea.
- **Línea base backend**: `.github/audit-baseline/trivy-backend-baseline.json` contiene
  las 114 vulnerabilidades corregibles ya existentes en las dependencias heredadas de
  Spring Boot 3.3.4 al incorporar CI. Cualquier hallazgo corregible nuevo falla; al
  actualizar dependencias hay que ejecutar la política y depurar entradas resueltas.
- Todos los reportes se suben como artefactos con retención de 7 a 14 días y el resumen
  se publica en `GITHUB_STEP_SUMMARY`.

## 7. Flujo `develop` �  `main` (pruebas �  producción)

1. Trabajar en ramas de feature con PR hacia `develop` (CI y Security obligatorios).
2. Al estabilizar, abrir PR de `develop` hacia `main`; los mismos checks deben pasar.
3. Una versión en `main` representa producción; no hay publicación de imágenes todavía.
4. Para releases futuras con etiquetas, se añadirá un workflow de imágenes que publique
   `testing` desde `develop` y `production` desde `main` con etiqueta inmutable por commit.

## 8. Pasos manuales en GitHub

1. Crear el repositorio remoto y subir las ramas: `prototipoH2`, `develop` y `main`
   (esta última con su commit vacío inicial). Mientras `main` esté vacía no contiene
   workflows, por lo que el **schedule semanal y `workflow_dispatch` pueden no estar
   disponibles**; para tenerlos activos desde el inicio, cambia la rama por defecto del
   repositorio a `develop` en **Settings �  General �  Default branch** (o espera a que
   `main` reciba la primera versión).
2. En **Settings �  Branches** crear reglas para `main` y `develop`:
   - Requerir pull request antes de merge.
   - Requerir estos checks: `Pinned external references (CI)`,
     `Pinned external references (Security)`, `Backend tests (Java 17)`,
     `Frontend tests and build (Angular 17, Node 22)`, `Static analysis and lint`,
     `Oracle migrations and startup smoke`, `Secret scan (gitleaks 8.24.2)`,
     `Dependency audit (npm + Trivy SBOM)`, `Semgrep SAST`.
   - No exigir `SonarCloud (optional quality gate)` si Sonar no está activado.
   - Opcional: bloquear force-push y exigir firma/linealidad.
3. En **Settings �  Secrets and variables �  Actions**:
   - Variable opcional `CI_RUNNER` (si se usa runner propio).
   - Para SonarCloud: variable `SONAR_ENABLED=true`, variables `SONAR_PROJECT_KEY` y
     `SONAR_ORGANIZATION`, y secreto `SONAR_TOKEN`. Crear antes el proyecto en
     SonarCloud con análisis CI y quality gate.
4. En **Settings �  Security** habilitar Dependabot alerts y Dependabot security updates;
   `.github/dependabot.yml` ya programa actualizaciones semanales agrupadas (Gradle, npm,
   GitHub Actions y Docker en `docker-compose.yml`). Las versiones/digests fijados en los
   workflows (Oracle, Semgrep, gitleaks, Trivy) y las reglas remotas de Semgrep
   (`p/security-audit`, `p/java`, etc.) no las actualiza Dependabot: hay que revisarlas
   periódicamente; las reglas de Semgrep se descargan de su registro en cada ejecución y
   una actualización del registro puede introducir nuevos hallazgos en `develop`.
5. No se configuran permisos de GHCR porque no se publican imágenes en esta entrega.

## 9. Validación local

```bash
# Workflows y referencias fijadas
node .github/scripts/check-pinned-refs.mjs

# Backend
cd backend
./gradlew test jacocoTestReport spotbugsMain bootJar cyclonedxBom

# Frontend
cd frontend
npm ci
npx tsc -p tsconfig.app.json --noEmit
npx tsc -p tsconfig.spec.json --noEmit
npm run lint
npx ng test --watch=false --browsers=ChromeHeadlessCI --code-coverage
npm run build -- --configuration production
```

Límites de validación local: al no existir todavía remoto de GitHub, los workflows no se
pueden ejecutar con Actions desde esta máquina; se validó su sintaxis YAML, el script de
referencias fijadas, las políticas de auditoría contra reportes reales y todos los
comandos de test/build/lint.
