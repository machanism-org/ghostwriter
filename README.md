<!-- @guidance: >>> ${guidances}/readme-content.md
# Additional Content

## Usage  
- Add the Ghostwriter CLI application jar download link: [![Download](https://custom-icon-badges.demolab.com/badge/-Download-blue?style=for-the-badge&logo=download&logoColor=white "Download")](https://sourceforge.net/projects/machanism/files/machai/ghostwriter/gw.zip/download) to the installation section.

## Resources
- [Ghostwriter MCP Server](https://github.com/machanism-org/gw-mcp-server)
-->

# Ghostwriter

[![Maven Central](https://img.shields.io/maven-central/v/org.machanism.machai/ghostwriter.svg)](https://central.sonatype.com/artifact/org.machanism.machai/ghostwriter) [![Download](https://img.shields.io/sourceforge/dt/machanism/machai%2Fghostwriter%2Freleases)](https://sourceforge.net/projects/machanism/files/machai/ghostwriter/releases/) [![bindex](https://img.shields.io/badge/bindex-blue.svg)](https://raw.githubusercontent.com/machanism-org/ghostwriter/refs/heads/main/bindex.json)

## Cloning and Getting Started

To clone and set up this project locally, follow these steps:

1. **Clone the repository:**
   ```bash
   git clone https://github.com/machanism-org/ghostwriter.git
   cd ghostwriter
   ```
2. **Build the project using Maven:**
   ```bash
   mvn clean install
   ```

## Introduction

Machai Ghostwriter is an AI-powered agent designed to work across project files, including source code, tests, documentation, website content, configuration, diagrams, and other relevant artifacts. It applies AI-assisted processing to scoped project content, helping teams maintain related materials consistently through reviewable and repeatable changes rather than limiting work to the file currently open in an editor.

Its conceptual foundations are [Guidance-Driven Processing (GDP)](https://www.machanism.org/guided-file-processing/index.html), which keeps durable instructions alongside the content they govern, and [Act-Driven Workflows (ADW)](https://www.machanism.org/act/index.html), which defines reusable, multi-step workflows. Together, these approaches support project-wide maintenance while preserving project-specific intent and enabling local and CI/CD use.

## Overview

Ghostwriter resolves runtime configuration, scans selected paths or patterns, and routes eligible content for processing. In Guidance mode, format-aware reviewers discover embedded `@guidance` directives and process files containing them. In Act mode, it executes a selected workflow and shares project context between steps. Configured GenAI providers can use registered tools for project-file operations, security-checked commands, web and REST access, and workflow control. The application is intended to work with all relevant project file types; automatic guidance discovery depends on an available reviewer for the file format, while Act workflows and file tools can address other artifacts.

### Project Structure

The application is organized around a command-line entry point and a shared project-processing core. Startup resolves configuration and selects Guidance or Act processing. The shared core traverses project content, applies path matching and exclusions, and delegates work to AI orchestration. Guidance processing uses format-aware reviewers to extract instructions; Act processing loads reusable definitions, merges settings, and coordinates ordered workflow episodes. Provider management connects processing to the configured GenAI service, while tool adapters expose controlled project-file, command, web, workflow, guidance, and context operations. The project-layout library supports project and module discovery. Project content, remote resources, and the model provider remain external to the application.

The site documentation describes a component diagram, but the referenced image is not present in this repository checkout; no unavailable image is embedded here.

## Machai Ghostwriter vs. Other Tools

Claude Code is a close comparison because it is an agentic command-line tool that can work across a repository, use tools, and support automated workflows. It also provides [GitHub Actions integration](https://code.claude.com/docs/en/github-actions), persistent project instructions, skills, hooks, and MCP integrations. Ghostwriter emphasizes explicit scan scopes, embedded per-file guidance, reusable Acts, and a Java CLI that can be invoked from build pipelines.

### Similarities and differences

- Both support multi-file repository work, tool-assisted tasks, reusable instructions, and command-line or automated use.
- Ghostwriter discovers maintenance instructions embedded beside governed content through `@guidance`; Claude Code uses project instruction files, skills, and task prompts.
- Ghostwriter explicitly traverses paths, glob patterns, regex targets, and project modules. Claude Code is task-oriented and does not use the same guidance-scanning lifecycle.
- Ghostwriter treats documentation, diagrams, configuration, and source artifacts as maintenance targets. Claude Code can also edit documentation and non-code files when instructed.
- Ghostwriter uses reusable Act definitions and Java tool adapters; Claude Code offers skills, hooks, plugins, and MCP integrations. Ghostwriter is a Maven-built Java CLI, while Claude Code provides dedicated GitHub Actions integration in addition to command-line automation.

GitHub Copilot offers repository agents, custom instructions, and [automation workflows](https://docs.github.com/en/copilot/concepts/agents/coding-agent/about-coding-agent). Cursor combines an AI-focused editor with multi-file agents, project rules, and a [headless CLI](https://cursor.com/docs/cli/headless). Tabnine focuses on IDE assistance and organization-aware context, with automation capabilities depending on product and deployment. All can assist with documentation, but Ghostwriter centers per-file embedded guidance and repeatable project artifact maintenance.

| Tool | Project-wide automation | Custom guidance | CI/CD integration | Documentation generation |
|---|---|---|---|---|
| Machai Ghostwriter | Scoped scans and Act workflows | Embedded `@guidance` and Acts | Invoke the Java CLI from pipeline jobs | First-class artifact maintenance |
| Claude Code | Repository agent and headless workflows | Project instructions and skills | GitHub Actions and headless CLI | Task- or workflow-driven |
| GitHub Copilot | Repository agents and automations | Repository instructions and custom agents | GitHub and agent workflows; feature-dependent | Chat and agent tasks |
| Cursor | Multi-file agents and headless scripts | Project rules and skills | Headless CLI; cloud features vary | Interactive or scripted tasks |
| Tabnine | Product- and deployment-dependent | Contextual and organization-specific, depending on edition | Deployment-dependent | Assistant-driven, depending on edition |

Capabilities vary by product version, plan, enabled features, permissions, and deployment; the table does not imply equivalent implementations. Generated changes and documentation should be reviewed and validated. Ghostwriter's distinguishing combination is repository-embedded guidance, broad artifact support, reusable workflows, and scoped batch execution.

## Key Features

- Scans project directories, individual paths, and `glob:` or `regex:` patterns.
- Processes embedded `@guidance` directives with format-aware reviewers.
- Supports Guidance mode and reusable, episode-driven Act workflows.
- Works across source code, tests, documentation, website content, configuration, diagrams, and other project artifacts.
- Integrates with configurable GenAI providers and models.
- Offers tools for project files, security-checked commands, web content, REST APIs, project context, and workflow execution.
- Supports exclusions, system instructions, and configurable concurrency.
- Packages as a Java CLI for local use and CI/CD automation.

## Installation and Getting Started

Build from source with Maven, or download and unpack the CLI delivery pack:

[![Download](https://custom-icon-badges.demolab.com/badge/-Download-blue?style=for-the-badge&logo=download&logoColor=white "Download")](https://sourceforge.net/projects/machanism/files/machai/ghostwriter/gw.zip/download)

The standard build targets **Java 8** (`maven.compiler.release` is `8`). Building from source requires Maven 3.x and a compatible JDK. Building the delivery pack additionally requires the `pack` profile and the `MACHANISM_PACK_DIR` environment variable. The complete pack's runtime may require a newer Java version depending on bundled dependencies and provider plugins. Processing also requires a configured supported Machai GenAI provider and model, any relevant credentials, and read/write access to the target project; remote providers and resources require network access.

To build the CLI pack on Windows:

```bat
set "MACHANISM_PACK_DIR=delivery"
mvn -Ppack clean install
```

Keep the executable JAR with its bundled libraries and plugins. The ordinary Maven library JAR alone is not a complete CLI installation.

## Usage

Run the executable JAR with a path or pattern to scan:

```bash
java -jar gw.jar "glob:**/*.md"
```

A positional target can be a relative path inside the project, a directory, a `glob:` pattern such as `glob:**/*.java`, or a `regex:` pattern such as `regex:^.*/[^/]+\\.java$`. Multiple targets can be supplied. If none is provided, Ghostwriter uses the configured path or the current directory. Absolute paths must remain inside the configured project directory.

### Typical Workflow

1. Install the CLI pack and configure the provider, model, credentials, and project directory.
2. Add precise `@guidance` directives to governed files, or create and select an Act workflow.
3. Start with a narrow path or pattern and configure exclusions where needed.
4. Run Ghostwriter, review its changes and command logs, and refine the guidance or workflow.
5. After local validation, reuse the scoped command in CI/CD; protect credentials and review the resulting diff and tests.

## Configuration

Command-line values take precedence over corresponding values loaded from the selected properties file. Run `java -jar gw.jar --help` for complete syntax and examples. The command-line interface accepts positional paths or patterns; without a positional target it uses `gw.path`, falling back to `.`.

| Option | Description | Default value |
|---|---|---|
| `-h`, `--help` | Print usage and exit without processing. | Not enabled |
| `-d <dir>`, `--projectDir <dir>` | Set the project root used for processing. | Configured project directory, otherwise the current working directory |
| `-c <file>`, `--config <file>` | Select a properties configuration file. | `gw.properties`; `-Dgw.config=...` can select another file if `--config` is absent |
| `-v`, `--verbose` | Request more detailed logging. | Not enabled; existing logging settings apply |
| `-t <n>`, `--threads <n>` | Set concurrent module processing; the count must be positive. | Configured thread count, otherwise serial processing |
| `-m <provider:model>`, `--model <provider:model>` | Select the GenAI provider and model, for example `OpenAI:gpt-5.1`. | Configured model, otherwise unset |
| `-i [text]`, `--instructions [text]` | Set system instructions; without a value, prompt on standard input. | Configured instructions, otherwise unset |
| `-e <list>`, `--excludes <list>` | Set comma-separated directories or patterns to skip. | Configured exclusions, otherwise unset |
| `-as <list>`, `--acts <list>` | In Act mode, set local directories or HTTP(S) locations for external Act definitions. | Configured Acts locations; built-in Acts are available on the classpath |
| `-a [name or prompt]`, `--act [name or prompt]` | Enable Act mode and select a named Act or task; without a value, read from standard input. | Guidance mode unless enabled; a blank Act input selects the built-in help Act |

For example, the following command runs a scoped scan with a selected model, concurrency, exclusions, and extra instructions:

```bash
java -jar gw.jar "glob:**/*.md" --projectDir . --model "OpenAI:gpt-5.1" --threads 4 --excludes "target,.git" --instructions "Keep headings consistent and preserve public links."
```

The default properties file may contain settings such as:

```properties
gw.acts=src/acts
GENAI_USERNAME=...
GENAI_PASSWORD=...
BINDEX_PASSWORD=...
```

Use the credentials required by the selected provider and keep secrets out of version control. In automation, supply values for options that would otherwise prompt on standard input. An explicit Act selection runs the chosen workflow over the targets; workflow episodes may still request input or repeat, so validate their behavior and set an appropriate job timeout.

## Resources

- [Machanism platform](https://www.machanism.org/)
- [Ghostwriter source repository](https://github.com/machanism-org/ghostwriter)
- [Ghostwriter on Maven Central](https://central.sonatype.com/artifact/org.machanism.machai/ghostwriter)
- [Ghostwriter MCP Server](https://github.com/machanism-org/gw-mcp-server)
- [Guidance-Driven Processing documentation](https://www.machanism.org/guided-file-processing/index.html)
- [Act-Driven Workflows documentation](https://www.machanism.org/act/index.html)
