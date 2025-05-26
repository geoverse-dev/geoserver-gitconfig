# GitCatalog Wicket App

Esta aplicación Wicket 8 permite:

1. Clonar automáticamente un repositorio Git desde configuración en `gitconfig.properties`.
2. Ver metadatos del repositorio.
3. Listar ramas.
4. Navegar el contenido del repositorio con último commit.

## Requisitos

- Java 11+
- Maven 3.6+

## Ejecutar

```bash
mvn clean compile exec:java -Dexec.mainClass=org.geoserver.gitcatalog.Main
```

O construir y ejecutar con Jetty:

```bash
mvn clean package
java -cp target/classes:$(mvn dependency:build-classpath -Dmdep.outputFile=cp.txt && cat cp.txt) org.geoserver.gitcatalog.Main
```

## Configuración

Editar el archivo:

```properties
src/main/resources/gitconfig.properties
```

Con:

```
repo.url=https://github.com/example/repo.git
repo.user=your_username
repo.token=your_token
repo.localPath=/tmp/localgitrepo
```

## Acceso

Una vez levantado, acceder en:

```
http://localhost:8080/
```
