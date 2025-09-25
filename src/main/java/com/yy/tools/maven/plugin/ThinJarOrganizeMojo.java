package com.yy.tools.maven.plugin;

import org.apache.maven.artifact.Artifact;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Properties;
import java.util.jar.JarFile;
import java.util.jar.Manifest;

/**
 * Maven Plugin for creating organized thin JAR distributions
 */
@Mojo(name = "organize", defaultPhase = LifecyclePhase.PACKAGE, requiresDependencyResolution = ResolutionScope.RUNTIME)
public class ThinJarOrganizeMojo extends AbstractMojo {

    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    private MavenProject project;

    @Parameter(defaultValue = "${project.build.directory}")
    private File buildDirectory;

    @Parameter(defaultValue = "${project.artifactId}")
    private String projectName;

    @Parameter(defaultValue = "lib")
    private String libDirectoryName;

    @Parameter(defaultValue = "config")
    private String configDirectoryName;

    @Parameter(defaultValue = "true")
    private boolean createStartupScripts;

    @Parameter
    private String mainClass;

    @Override
    public void execute() throws MojoExecutionException {
        try {
            getLog().info("Creating organized thin JAR distribution...");

            // 创建项目目录结构
            Path projectDir = Paths.get(buildDirectory.getAbsolutePath(), projectName);
            Path libDir = projectDir.resolve(libDirectoryName);
            Path configDir = projectDir.resolve(configDirectoryName);

            Files.createDirectories(projectDir);
            Files.createDirectories(libDir);
            Files.createDirectories(configDir);

            // 复制thin jar
            copyThinJar(projectDir);

            // 复制依赖到lib目录（如果存在）
            copyDependencies(libDir);

            // 复制配置文件到config目录
            copyConfigFiles(configDir);

            // 生成启动脚本
            if (createStartupScripts) {
                createStartupScripts(projectDir);
            }

            getLog().info("Organized thin JAR distribution created at: " + projectDir.toString());
            getLog().info("Structure:");
            getLog().info("├── " + project.getBuild().getFinalName() + ".jar (thin jar)");
            getLog().info("├── " + libDirectoryName + "/ (dependencies)");
            getLog().info("├── " + configDirectoryName + "/ (configuration files)");
            if (createStartupScripts) {
                getLog().info("├── start.bat (Windows startup script)");
                getLog().info("└── start.sh (Unix startup script)");
            }

        } catch (Exception e) {
            throw new MojoExecutionException("Error creating organized thin JAR distribution", e);
        }
    }

    private void copyThinJar(Path projectDir) throws IOException {
        String finalName = project.getBuild().getFinalName();

        // 优先查找 .jar.original (Spring Boot thin jar)
        Path originalJar = Paths.get(buildDirectory.getAbsolutePath(), finalName + ".jar.original");
        Path normalJar = Paths.get(buildDirectory.getAbsolutePath(), finalName + ".jar");
        Path targetJar = projectDir.resolve(finalName + ".jar");

        if (Files.exists(originalJar)) {
            Files.copy(originalJar, targetJar, StandardCopyOption.REPLACE_EXISTING);
            getLog().info("Copied thin JAR: " + originalJar.getFileName());
        } else if (Files.exists(normalJar)) {
            Files.copy(normalJar, targetJar, StandardCopyOption.REPLACE_EXISTING);
            getLog().info("Copied JAR: " + normalJar.getFileName());
        } else {
            getLog().warn("No JAR file found. Expected: " + originalJar.toString() + " or " + normalJar.toString());
        }
    }

    private void copyDependencies(Path libDir) throws IOException {
        getLog().info("Copying project dependencies to lib directory...");

        // 直接从Maven项目获取依赖
        for (Artifact artifact : project.getArtifacts()) {
            if (artifact.getFile() != null && artifact.getFile().exists()) {
                Path source = artifact.getFile().toPath();
                Path target = libDir.resolve(artifact.getFile().getName());

                try {
                    Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
                    getLog().debug("Copied dependency: " + artifact.getFile().getName());
                } catch (IOException e) {
                    getLog().warn("Failed to copy dependency: " + artifact.getFile().getName() + " - " + e.getMessage());
                }
            } else {
                getLog().warn("Dependency file not found: " + artifact);
            }
        }

        long dependencyCount = Files.list(libDir).count();
        getLog().info("Copied " + dependencyCount + " dependencies to lib directory");
    }

    private void copyConfigFiles(Path configDir) throws IOException {
        Path resourcesDir = Paths.get(project.getBasedir().getAbsolutePath(), "src", "main", "resources");
        if (Files.exists(resourcesDir) && Files.isDirectory(resourcesDir)) {
            Files.walk(resourcesDir)
                    .filter(Files::isRegularFile)
                    .filter(path -> {
                        String fileName = path.getFileName().toString().toLowerCase();
                        return fileName.endsWith(".yml") || fileName.endsWith(".yaml") ||
                               fileName.endsWith(".properties") || fileName.endsWith(".xml") ||
                               fileName.endsWith(".json");
                    })
                    .forEach(source -> {
                        try {
                            Path relativePath = resourcesDir.relativize(source);
                            Path target = configDir.resolve(relativePath);
                            Files.createDirectories(target.getParent());
                            Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
                        } catch (IOException e) {
                            getLog().warn("Failed to copy config file: " + source.getFileName());
                        }
                    });
            getLog().info("Copied configuration files to config directory");
        }
    }

    private void createStartupScripts(Path projectDir) throws IOException {
        String finalName = project.getBuild().getFinalName();
        String mainClass = getMainClass();

        // Windows startup script
        String batContent = createBatScript(finalName, mainClass);
        Files.write(projectDir.resolve("start.bat"), batContent.getBytes());

        // Unix startup script
        String shContent = createShScript(finalName, mainClass);
        Path shScript = projectDir.resolve("start.sh");
        Files.write(shScript, shContent.getBytes());

        // Make shell script executable
        if (!System.getProperty("os.name").toLowerCase().contains("windows")) {
            shScript.toFile().setExecutable(true);
        }

        getLog().info("Created startup scripts");
    }

    private String getMainClass() {
        // 1. 优先使用插件configuration中的mainClass配置
        if (mainClass != null && !mainClass.trim().isEmpty()) {
            getLog().info("Using configured mainClass: " + mainClass);
            return mainClass;
        }

        // 2. 从 Spring Boot 配置获取
        Properties props = project.getProperties();
        Object startClass = props.get("start-class");
        if (startClass != null) {
            getLog().info("Found start-class: " + startClass);
            return startClass.toString();
        }

        // 3. 从 exec.mainClass 获取
        Object execMainClass = props.get("exec.mainClass");
        if (execMainClass != null) {
            getLog().info("Found exec.mainClass: " + execMainClass);
            return execMainClass.toString();
        }

        // 4. 尝试从thin JAR的MANIFEST.MF获取Main-Class
        try {
            String finalName = project.getBuild().getFinalName();
            Path originalJar = Paths.get(buildDirectory.getAbsolutePath(), finalName + ".jar.original");

            if (Files.exists(originalJar)) {
                try (JarFile jarFile = new JarFile(originalJar.toFile())) {
                    Manifest manifest = jarFile.getManifest();
                    if (manifest != null && manifest.getMainAttributes() != null) {
                        String mainClass = manifest.getMainAttributes().getValue("Main-Class");
                        if (mainClass != null && !mainClass.trim().isEmpty()) {
                            getLog().info("Found Main-Class in thin JAR manifest: " + mainClass);
                            return mainClass;
                        }
                    }
                }
            }
        } catch (IOException e) {
            getLog().debug("Failed to read thin JAR manifest: " + e.getMessage());
        }

        // 5. 尝试从常规JAR的MANIFEST.MF获取Main-Class
        try {
            String finalName = project.getBuild().getFinalName();
            Path jarPath = Paths.get(buildDirectory.getAbsolutePath(), finalName + ".jar");

            if (Files.exists(jarPath)) {
                try (JarFile jarFile = new JarFile(jarPath.toFile())) {
                    Manifest manifest = jarFile.getManifest();
                    if (manifest != null && manifest.getMainAttributes() != null) {
                        String mainClass = manifest.getMainAttributes().getValue("Main-Class");
                        if (mainClass != null && !mainClass.trim().isEmpty()) {
                            getLog().info("Found Main-Class in JAR manifest: " + mainClass);
                            return mainClass;
                        }
                    }
                }
            }
        } catch (IOException e) {
            getLog().debug("Failed to read JAR manifest: " + e.getMessage());
        }

        // Default fallback - 提示用户配置
        getLog().warn("Could not detect main class. Please configure mainClass in plugin configuration:");
        getLog().warn("  <configuration>");
        getLog().warn("    <mainClass>com.yourpackage.YourMainClass</mainClass>");
        getLog().warn("  </configuration>");
        return "com.example.Application";
    }

    private String createBatScript(String jarName, String mainClass) {
        return String.format(
            "@echo off\n" +
            "REM Auto-generated startup script\n" +
            "echo Starting %s...\n\n" +
            "set JAR_NAME=%s.jar\n" +
            "set CLASSPATH=lib\\*\n" +
            "set JVM_OPTS=-Xms256m -Xmx512m -cp \"%%JAR_NAME%%;%%CLASSPATH%%\"\n" +
            "set APP_OPTS=--server.port=8080\n\n" +
            "if not exist \"%%JAR_NAME%%\" (\n" +
            "    echo Error: JAR file not found: %%JAR_NAME%%\n" +
            "    pause\n" +
            "    exit /b 1\n" +
            ")\n\n" +
            "java %%JVM_OPTS%% %s %%APP_OPTS%%\n" +
            "pause\n",
            projectName, jarName, mainClass
        );
    }

    private String createShScript(String jarName, String mainClass) {
        return String.format(
            "#!/bin/bash\n\n" +
            "# Auto-generated startup script\n" +
            "echo \"Starting %s...\"\n\n" +
            "JAR_NAME=\"%s.jar\"\n" +
            "CLASSPATH=\"lib/*\"\n" +
            "JVM_OPTS=\"-Xms256m -Xmx512m -cp $JAR_NAME:$CLASSPATH\"\n" +
            "APP_OPTS=\"--server.port=8080\"\n\n" +
            "if [ ! -f \"$JAR_NAME\" ]; then\n" +
            "    echo \"Error: JAR file not found: $JAR_NAME\"\n" +
            "    exit 1\n" +
            "fi\n\n" +
            "java $JVM_OPTS %s $APP_OPTS\n",
            projectName, jarName, mainClass
        );
    }
}