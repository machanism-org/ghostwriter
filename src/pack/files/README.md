# Ghostwriter CLI

## Application overview

Machai Ghostwriter is a Java command-line AI agent for project-wide file processing. It scans selected files, directories, glob patterns, or regular-expression paths and applies GenAI-assisted guidance to source code, tests, documentation, website content, configuration, diagrams, and other project artifacts. Guidance mode is the default; Act mode executes a reusable prompt workflow against a project.

Typical uses include maintaining documentation, applying repeatable repository-wide changes, processing selected file types in batch, and running controlled updates locally or in CI/CD. Review generated changes before committing them.

Supported provider/model forms represented by this pack include:

- **CodeMie**, for example `CodeMie:gpt-5-2-2025-12-11`.
- **OpenAI-compatible services**, for example `OpenAI:gpt-5.1`, optionally using `OPENAI_BASE_URL` for a compatible endpoint.

Provider availability, authentication, and endpoint behavior are supplied by the bundled GenAI client.

## Installation

### Prerequisites

- A Java runtime compatible with the complete delivery pack and selected provider libraries. The Maven project sets `maven.compiler.release` to `8` for Ghostwriter itself; dependencies may require a newer runtime.
- A reachable GenAI provider/model, valid credentials, and any required endpoint configuration.
- Read/write access to the project being processed.
- Either the delivery pack or a source checkout with Maven and access to the dependency repositories.
- Version control is recommended so generated edits can be reviewed and reverted.

### Use the delivery pack

1. Download the [Ghostwriter CLI pack](https://sourceforge.net/projects/machanism/files/machai/ghostwriter/gw.zip/download).
2. Extract it to a local directory, keeping the bundled libraries and provider plugins together with `gw.jar`.
3. Copy or edit the supplied `gw.properties` file. Ghostwriter loads `gw.properties` by default when it exists in the project directory.
4. Configure the provider/model and credentials without committing secrets.
5. Verify the installation:

```text
java -jar gw.jar --help
```

The supplied properties file selects `CodeMie:gpt-5-2-2025-12-11` and contains commented examples for CodeMie and OpenAI-compatible credentials.

### Build from source

From the repository checkout:

```sh
mvn clean install
```

The `pack` profile builds `target/gw.jar` and the delivery-pack output. It requires `MACHANISM_PACK_DIR`:

```sh
MACHANISM_PACK_DIR=/path/to/pack mvn -Ppack clean install
```

On Windows:

```bat
set "MACHANISM_PACK_DIR=C:\path\to\pack"
mvn -Ppack clean install
```

## How to run

```text
java -jar gw.jar <path> [options]
```

`<path>` may be a relative file or directory, a path inside the project root, a glob such as `glob:**/*.java`, or a regex such as `regex:^.*/[^/]+\\.java$`. Multiple positional paths are accepted. If no path is supplied, Ghostwriter uses `gw.path`, then `.`. Absolute paths must be inside the configured project directory.

There is no separate `--root` option. Use `-d`/`--projectDir` or `project.dir` to set the project root; relative scan paths are resolved against it. Command-line settings take precedence over the corresponding properties-file values.

### Command-line options

These are all options defined by `org.machanism.machai.gw.processor.Ghostwriter`:

| Option | Description | Default or context |
|---|---|---|
| `-h`, `--help` | Print usage, options, and examples, then exit. | Disabled. |
| `-d <path>`, `--projectDir <path>` | Set the project root used to resolve and scan paths. | `project.dir`; otherwise the current user directory. |
| `-c <file-or-directory>`, `--config <file-or-directory>` | Select a configuration file. A relative value is resolved against the initial project directory, before `--projectDir` is applied. A value ending in `.properties` is loaded as a file; another value is treated as a directory containing `gw.properties`. | `gw.properties`; `-Dgw.config=...` selects an alternate location when `--config` is absent. |
| `-v`, `--verbose` | Apply the bundled verbose logging configuration during startup. | Disabled; normal packaged logging configuration applies. |
| `-n`, `--non-recursive` | In Act mode, process only the current project and do not recurse into its modules. It has no effect in Guidance mode. | Disabled; Act mode recurses into modules by default. |
| `-t <n>`, `--threads <n>` | Set the number of concurrent processing threads. The value must be a positive integer. | `gw.threads`; otherwise the processor's default behavior (serial module processing). |
| `-m <provider:model>`, `--model <provider:model>` | Select the GenAI provider and model. | `gw.model`; otherwise unset. |
| `-i [text]`, `--instructions [text]` | Set system instructions. Without a value, read them from standard input. | `gw.instructions`; otherwise unset. |
| `-e <csv>`, `--excludes <csv>` | Set a comma-separated list of paths/patterns to exclude from processing. | `gw.excludes`; otherwise no configured exclusions. |
| `-as <locations>`, `--acts <locations>` | Set the location of predefined Act files. | `gw.acts`; otherwise built-in Acts on the classpath. |
| `-a [name or prompt]`, `--act [name or prompt]` | Enable Act mode and select an Act or prompt. Without a value, read it from standard input. | Guidance mode unless present. |

### Configuration properties

Put application settings in the selected Java properties file. The `gw.config` key is a Java system-property override used to select the file; it is not a setting read from the properties file. These are the configuration values consumed by the `Ghostwriter` entry point and its processors:

| Property | Description | Default or context |
|---|---|---|
| `project.dir` | Base project directory (project root). | Current user directory when absent; overridden by `-d`. |
| `gw.model` | GenAI provider/model identifier. | No code-level default; the supplied pack's `gw.properties` selects `CodeMie:gpt-5-2-2025-12-11`. Overridden by `-m`. |
| `gw.instructions` | Default system instructions. | Unset unless configured; overridden by `-i`. |
| `gw.excludes` | Comma-separated paths/patterns to exclude. | Unset unless configured; overridden by `-e`. |
| `gw.threads` | Concurrent processing thread count; must be a positive integer. | Processor default unless configured; overridden by `-t`. |
| `gw.path` | Default file, directory, glob, or regex scan target. | `.` when absent; positional paths take precedence. |
| `gw.acts` | Location(s) of external Act definitions. | Built-in Acts unless configured; overridden by `-as`. |
| `gw.act` | Default Act name or prompt. It is used only when Act mode is enabled; setting it alone does not enable Act mode. | Unset unless configured; an explicit `--act` value takes precedence. |
| `gw.config` (JVM system property) | Selects the configuration file or directory. A non-`.properties` value is treated as a directory containing `gw.properties`. | `gw.properties` when absent; `-c` takes precedence. Relative paths use the initial project directory. |

Example `gw.properties`:

```properties
project.dir=.
gw.model=CodeMie:gpt-5-2-2025-12-11
gw.threads=4
gw.excludes=.git,target,node_modules
gw.path=src
gw.instructions=Keep headings consistent and preserve public links.
```

The packaged `gw.properties` selects the default CodeMie model and contains commented credential examples. Its optional project, instructions, and exclusion examples can be enabled and customized. If using OpenAI or another OpenAI-compatible provider instead, set `gw.model` (or pass `--model`) to the provider/model identifier expected by the bundled client and configure the corresponding credentials and endpoint.

### Credentials and system properties

Use process environment variables for provider credentials, as required by the GenAI client. Do not commit secrets:

- CodeMie: `GENAI_USERNAME` and `GENAI_PASSWORD`.
- OpenAI-compatible services: `OPENAI_API_KEY` and, for a non-default endpoint, `OPENAI_BASE_URL`.

Unix:

```sh
export OPENAI_API_KEY="your-api-key"
export OPENAI_BASE_URL="https://your-openai-compatible-endpoint"
java -Dgw.config=production.properties -jar gw.jar src
```

Windows:

```bat
set "GENAI_USERNAME=your_codemie_username"
set "GENAI_PASSWORD=your_codemie_password"
java -Dgw.config=production.properties -jar gw.jar src
```

`gw.config` is the Java system-property override read by this CLI entry point. Other runtime settings are configured in the properties file or with their command-line options. `--config` takes precedence over `-Dgw.config`. The properties file is loaded relative to the initial project directory; set `--config` explicitly if it is not at that location.

### Unix examples

```sh
# Guidance mode with root, model, instructions, exclusions, and concurrency
java -jar gw.jar "glob:**/*.md" -d /work/my-project \
  -m OpenAI:gpt-5.1 -t 4 -e ".git,target" \
  -i "Keep headings consistent and preserve public links."

# Prompt for instructions
java -jar gw.jar src --instructions

# Run an Act from a local directory
java -jar gw.jar . --acts ./src/acts --act "> Summarize the repository"

# Run an Act without recursively processing project modules
java -jar gw.jar . --act code-doc --non-recursive
```

### Windows examples

```bat
rem Guidance mode with root, model, instructions, exclusions, and concurrency
java -jar gw.jar "glob:**/*.md" -d C:\work\my-project -m OpenAI:gpt-5.1 -t 4 -e ".git,target" -i "Keep headings consistent."

rem Prompt for instructions
java -jar gw.jar src --instructions

rem Run an Act from a local directory
java -jar gw.jar . --acts .\acts --act "Summarize the repository"

rem Run an Act without recursively processing project modules
java -jar gw.jar . --act code-doc --non-recursive
```

A trailing backslash in interactive input continues the value on the next line. Run `java -jar gw.jar --help` for the built-in path syntax and examples. The help text prints the complete options list.

## Troubleshooting and support

- **Authentication or provider errors:** verify the provider/model spelling, credentials, endpoint, network access, account permissions, and quota.
- **Missing files or unexpected scans:** set `-d` explicitly, verify the positional path or `gw.path`, check glob/regex syntax, and inspect `gw.excludes`. Absolute paths must remain below the project directory.
- **Configuration not loaded:** check the `-c` path or `-Dgw.config` value. A missing default `gw.properties` is tolerated; an explicitly selected file that cannot be loaded fails startup. Configuration paths are resolved from the initial project directory.
- **Act not found:** verify `--acts`/`gw.acts` and the requested `--act` value.
- **Thread errors:** ensure `--threads`/`gw.threads` is a valid positive integer.
- **Logs and debug output:** lifecycle, configuration, scan, failure, and usage messages use SLF4J and the packaged logging backend. Use `-v`/`--verbose` for the bundled verbose logging configuration; for further diagnostics, configure the active backend's logger levels. The CLI does not define a fixed log-file location.
- **Review changes:** inspect `git diff` or the equivalent before publishing results.

## Documentation and contact

- [Machanism platform](https://www.machanism.org/)
- [Ghostwriter source repository and support](https://github.com/machanism-org/ghostwriter)
- [Ghostwriter documentation](https://machai.machanism.org/ghostwriter/index.html)
- [Maven Central](https://central.sonatype.com/artifact/org.machanism.machai/ghostwriter)
- [Guidance-Driven Processing](https://www.machanism.org/guided-file-processing/index.html)
- [Act-Driven Workflows](https://www.machanism.org/act/index.html)
- [Bindex Core](https://machai.machanism.org/bindex-core/index.html)
- [CLI download](https://sourceforge.net/projects/machanism/files/machai/ghostwriter/gw.zip/download)

Ghostwriter is released under the Apache License 2.0. For provider-specific authentication, consult the selected GenAI client/provider documentation.
