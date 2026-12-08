# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

XWiki extension (groupId `com.xwiki.projectmanagement`, parent `com.xwiki.parent:xwikisas-parent-platform`) that integrates project management tools into XWiki. Minimal supported XWiki version: 15.10. OpenProject is currently the only concrete integration.

## Build and test

Standard XWiki Maven build (Checkstyle, Revapi and JaCoCo coverage checks come from the parent POM; per-module minimum coverage is set by `xwiki.jacoco.instructionRatio` in the module poms).

```
mvn clean install                       # all modules, with unit tests and quality checks
mvn clean install -pl project-management-macro -am
mvn test -pl project-management-livedata -Dtest=ProjectManagementEntryStoreTest
mvn test -pl <module> -Dtest=ProjectManagementEntryStoreTest#someMethod
mvn xar:format -pl project-management-openproject/project-management-openproject-ui   # after editing wiki page XML
```

`project-management-macro` also has rendering tests (`IntegrationTests`, `RenderingTestSuite`) driven by the `*.test` files in `src/test/resources`, using a fake `test` client (`internal/TestClient`, data in `testclient/workitems.json`).

`project-management-macro` also has JavaScript unit tests, run with Vitest from `src/test/node` (`__tests__/*.test.js`): the `frontend-maven-plugin` installs Node and pnpm in `target` and runs them in the `test` phase of `mvn install` (versions in the module pom; `pnpm-lock.yaml` is committed, `CI=true` keeps it frozen). `-DskipTests` and `-Dmaven.test.skip` skip them, Node and pnpm included (no registry access during a release); `mvn clean` removes `src/test/node/node_modules`. The tested scripts are the AMD files served to the browsers, evaluated with a stub `define` (`src/test/node/queryWriter.js`), not copies. To iterate without Maven: `cd project-management-macro/src/test/node && pnpm install && pnpm run test:unit`.

The round trip of the filter builder (builder filters → query written by `queryWriter.js` → filters parsed by the Java `WorkItemQueryResource` → builder filters) is split between the two languages through `src/test/resources/queryWriter/roundTripCases.json`: Vitest checks that the writer writes each `query` and reads its `parsed` filters back into the same builder filters, `QueryWriterRoundTripTest` checks that the Java parser parses each query into its `parsed` filters. After changing the writer's random cases, run `pnpm run generate:round-trip` (in `src/test/node`); after changing the parser (or regenerating), run `mvn test -pl project-management-macro -Dtest=QueryWriterRoundTripTest -DupdateRoundTripCases=true` and review the diff of the JSON file.

### Functional (Docker) tests

They live in `project-management-test/project-management-test-docker` (tests under `src/test/it`, page objects in `project-management-test-pageobjects`). They only run in the `integration-tests` profile, and need Docker: they start XWiki, a browser and an OpenProject instance (OpenProject takes minutes to start, it is started once and shared by all test classes through `AllIT`).

```
mvn clean install -Pintegration-tests,docker                 # all tests (AllIT)
# a single class, from project-management-test-docker, once the other modules are installed
mvn clean install -Pdocker -Dit.test=OpenProjectChartMacroIT
```

When XWiki runs outside Docker (the default Jetty standalone engine), it reaches the OpenProject container through the Docker bridge (`172.17.0.1`), which only works on Linux. On macOS, the `macos` profile of `project-management-test-docker` (activated automatically by the OS) runs XWiki in a container instead, so that it shares the network of the browser and OpenProject: it sets `xwiki.test.ui.servletEngine=tomcat` and `xwiki.test.ui.servletEngineTag=9-jdk17` (the default Tomcat image uses a JDK that XWiki 15.10 doesn't support), both overridable with `-D`.

To reuse an existing OpenProject instance (see `ExternalOpenProjectInstance`), pass `-Dopenproject.url=http://172.17.0.1:8082`, `-Dopenproject.username` / `-Dopenproject.password` (default `Admin` / `admin`), and optionally `-Dopenproject.clientId` / `-Dopenproject.clientSecret` to reuse an OAuth application. The instance must not require users to log in ("Authentication required" off in its authentication settings, which the test container sets with `OPENPROJECT_LOGIN__REQUIRED=false`), since `OpenProjectMacroIT` checks that guests see the work packages of the public demo project.

The `project-management-test` poms declare their own parent version and are not bumped automatically with the root version. Before running functional tests, check that they match the root `pom.xml` version and install the root modules first (`mvn install -DskipTests`), otherwise stale XARs from `~/.m2` get tested.

Even then, the XWiki under test resolves the dependencies of the installed extensions from the repositories declared in their POMs (the xwikisas parent declares the public store snapshot repository) before the local Maven repository: when the store holds a snapshot of the same version (deployed from `main`), the tests run the store's jars, not the local ones. To test changes to Java code locally, temporarily build everything under a version the store doesn't have (e.g. replace `1.4.0-SNAPSHOT` by `1.4.0-local-SNAPSHOT` in all the poms), then revert. On macOS with Tomcat, copying the WAR into the container can also exhaust the failsafe JVM heap: pass a larger `-Xmx` in the failsafe `argLine` if it fails with an `OutOfMemoryError`.

### Release

```
mvn release:prepare -Pintegration-tests,docker -DskipTests -Darguments="-N"
mvn release:perform -Pintegration-tests,docker -DskipTests -Darguments="-DskipTests"
```

Both profiles are needed: `integration-tests` adds `project-management-test` to the build and `docker` adds `project-management-test-docker` to it, so without `docker` the release plugin doesn't update the version of the `project-management-test-docker` pom.

## Architecture

The generic layer is tool-agnostic; a tool integration plugs in by providing components with its own hint (e.g. `openproject`).

- **`project-management-api`**: the `ProjectManagementClient` role (get/create/update/delete work items, `projects()`), the generic `WorkItem` / `Project` / `PaginatedResult` model, and `ProjectManagementManager`, which looks up the client component by its hint (the `client` string passed around everywhere). `ProjectManagementClientExecutionContext` carries per-execution values such as `client` and `translationPrefix`. Also exposes generic REST resources and `WorkItemPropertyDisplayer`s (string, date, list, linkable).
- **`project-management-livedata`**: a LiveData source with hint `projectmanagement`. Its source parameters include the client id; the entry store delegates to `ProjectManagementManager`, and the configuration resolver lets each client contribute its own LiveData configuration (e.g. `OpenProjectLivedataConfigurationResolver`).
- **`project-management-macro`**: abstract macros that integrations extend. `AbstractProjectManagementMacro` turns its parameters into a LiveData macro call (source `projectmanagement`, client added via `addToSourceParams`) and chooses a displayer (`WorkItemsDisplayer`, `displayer` parameter: table, cards, single, inline, list, enum; `workItemsDisplayer` is its deprecated alias); it supports async rendering. Also holds the shared filter/property/preset parameter types and the macro editor JS and templates (filter builder, including the series of the charts).
- **`project-management-chart`**: the generic chart support: `AbstractProjectManagementChartMacro` renders Chart.js charts (pie/bar/line/doughnut displayers), with the chart parameter types, their macro editor widgets (chart type, chart options, series, series names, with their Vitest tests, which use scripts of `project-management-macro`) and the REST resource describing the options of each chart type. It brings Chart.js (`application-chartjs-ui`).
- **`project-management-calendar`**: abstract calendar macro (FullCalendar) fed by a `CalendarEventProvider` per client, with its REST resource.
- **`project-management-presets`**: saved filter/property presets stored as wiki objects (`PresetsManager`, `-ui` XAR).
- **`project-management-relations`**: relations between wiki pages and external work items (`RelationsManager`, REST, `-ui` XAR).
- **`project-management-openproject`**: the OpenProject integration.
  - `-api`: `OpenProjectClient` (the `openproject` `ProjectManagementClient`), the REST API client (`DefaultOpenProjectApiClient`, wrapped by `CachingOpenProjectApiClient`, built through `OpenProjectApiClientFactory`), bearer authentication, the access of the users to the connections (`OpenProjectAccess`: their OpenProject account through the `OpenProjectOAuth` role when it's installed, otherwise the public data), connection configuration (`OpenProjectConfiguration`, `OpenProjectConnection`), filter/sort mapping to OpenProject queries (`internal/processing`), and OpenProject-specific REST resources.
  - `-macro`: the concrete macros (`openproject`, assigned-to-me, news, projects, spent time, create work package, ...). Macro parameter labels/descriptions are in `src/main/resources/ApplicationResources.properties`. Some macros extend the generic abstract macros, the "direct" ones extend `AbstractOpenProjectDirectMacro`. `LicenseChecker` gates them on the XWiki SAS licensing. The macro editor widgets of the OpenProject macros (JS, `html_displayer` templates) stay here, with their Vitest tests, except the ones of the optional features.
  - `-calendar` ("OpenProject Integration - Calendar"): the OpenProject calendar macro, its event provider and the macro editor widget of its event types (with its Vitest tests), on top of `project-management-calendar` (Full Calendar). When it's not installed, the space creation listener (`MissingFeatureMacroRemover`) removes its macro, and its section, from the pages created from the templates.
  - `-chart` ("OpenProject Integration - Charts"): the OpenProject chart and open/closed macros, on top of `project-management-chart`, with their editor widgets (series, chart options, chart preset) and the OpenProject wording of the chart options; its tests use the test-jar of `-macro`. When it's not installed, the space creation listener removes their macros from the pages created from the templates, with the columns, container and section left empty.
  - `-oauth` and `-oauth-ui` ("OpenProject Integration - OAuth Accounts"): the OpenProject accounts of the users, through the OAuth2 client of the OpenID Connect extension: `DefaultOpenProjectOAuth` (the `OpenProjectOAuth` role), and the pages `OpenProject.Code.RenewOAuthConnection` (connect an account) and `OpenProject.Code.UserProfileUIX` (the OpenProject section of the user profile), with their translations (`OpenProject.Code.OAuthTranslations`). When they're not installed, the users can't connect an account (`UserAccountsSupport`): the administration only offers the "public data" access mode, and the connections whose stored access mode allows user accounts keep it but only show their public data, if it allows them.
  - `-ui`: wiki pages (XAR) under `OpenProject/`: administration/connection classes and sheets, CKEditor plugin, templates, translations. The licensed extension ("OpenProject Integration (Pro)"). The calendar, charts and OAuth modules are its optional dependencies: installed (and reinstalled on upgrade) with it, they can be uninstalled without it. They aren't licensed, while the dependencies that are licensed themselves (today `-macro` and the URL Shortener UI) must stay mandatory: the licensing ignores the optional dependencies when it computes the features of a license, so making one optional changes the licenses.
  - `-xip`: packaged XIP bundle for offline install. Maven doesn't resolve optional dependencies transitively, so it depends on the optional features directly (and so does `project-management-test-docker`).

`documentation.md` documents the REST endpoints used by the OpenProject side of the integration (get/create pages by id, link pages to work packages/projects, search linked or mentioning pages, create a space from a template, instance id), exposed under `/xwiki/rest`.
