# Thin JAR Maven Plugin

提供多种方式将Spring Boot项目打包为thin JAR结构，便于网络传输和部署。

## 方案概述

### 方案1：Maven Plugin（推荐）
自定义Maven插件，提供最大灵活性和可配置性。

### 方案2：Profile模板
简单易用的profile配置，直接复制到项目中使用。

### 方案3：Parent POM
继承方式，适合企业级项目统一管理。

## 使用方式

### 方案1：Maven Plugin使用

1. 安装插件到本地仓库：
```bash
cd thin-jar-maven-plugin
mvn clean install
```

2. 在项目中使用：
```xml
<plugin>
    <groupId>com.yy.tools</groupId>
    <artifactId>thin-jar-maven-plugin</artifactId>
    <version>1.0.0</version>
    <executions>
        <execution>
            <phase>package</phase>
            <goals>
                <goal>organize</goal>
            </goals>
        </execution>
    </executions>
    <configuration>
        <projectName>${project.artifactId}</projectName>
        <libDirectoryName>lib</libDirectoryName>
        <configDirectoryName>config</configDirectoryName>
        <createStartupScripts>true</createStartupScripts>
        <mainClass>com.example.demo.YourMainClass</mainClass>
    </configuration>
</plugin>
```

### 方案2：Profile模板使用

1. 将 `thin-jar-profile-template.xml` 中的profile复制到项目pom.xml的profiles节点中

2. 添加必要属性：
```xml
<properties>
    <start-class>com.example.demo.YyDemoApplication</start-class>
</properties>
```

3. 执行构建：
```bash
mvn clean package -Pthin-jar
```

### 方案3：Parent POM使用

1. 发布parent pom到仓库或本地：
```bash
mvn clean install -f thin-jar-parent-pom.xml
```

2. 项目继承parent：
```xml
<parent>
    <groupId>com.yy.tools</groupId>
    <artifactId>thin-jar-parent</artifactId>
    <version>1.0.0</version>
</parent>
```

3. 执行构建：
```bash
mvn clean package -Dthin.jar=true
```

## 输出结构

所有方案都会生成如下目录结构：
```
target/
└── {project-name}/
    ├── {project-name}-{version}.jar  # thin jar (12KB)
    ├── lib/                          # 依赖包目录
    │   ├── spring-boot-*.jar
    │   ├── jackson-*.jar
    │   └── ...
    ├── config/                       # 配置文件目录
    │   ├── application.yml
    │   ├── logback-spring.xml
    │   └── ...
    ├── start.bat                     # Windows启动脚本
    └── start.sh                      # Unix启动脚本
```

## 优势对比

| 方案 | 优点 | 缺点 | 适用场景 |
|------|------|------|----------|
| Maven Plugin | 最灵活，可扩展 | 需要安装插件 | 企业级，需要定制 |
| Profile模板 | 简单，即插即用 | 配置冗余 | 小项目，快速使用 |
| Parent POM | 统一管理，维护简单 | 需要继承关系 | 企业级，多项目 |

## 自定义配置

### 可配置参数：
- `projectName`: 项目目录名称
- `libDirectoryName`: 依赖目录名称
- `configDirectoryName`: 配置目录名称
- `createStartupScripts`: 是否创建启动脚本
- `mainClass`: 主类名称（推荐配置）

### 主类配置优先级：
1. 插件configuration中的`mainClass`配置（优先级最高）
2. Spring Boot的`start-class`属性
3. Maven exec插件的`exec.mainClass`属性
4. JAR文件MANIFEST.MF中的Main-Class属性

### 启动方式：
生成的启动脚本使用类路径模式启动：
- Windows: `java -cp "app.jar;lib/*" com.example.MainClass`
- Linux: `java -cp "app.jar:lib/*" com.example.MainClass`

### 启动脚本定制：
生成的启动脚本可以根据需要修改JVM参数、端口、环境变量等配置。