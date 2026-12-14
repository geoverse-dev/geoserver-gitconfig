SHELL := /bin/bash
.DEFAULT_GOAL := verify
JAVA_HOME_OVERRIDE ?= $(shell dirname "$$(dirname "$$(readlink -f "$$(command -v javac)")")")
MVN := JAVA_HOME="$(JAVA_HOME_OVERRIDE)" mvn

.PHONY: test coverage verify install cloud-test cloud-coverage cloud-verify verify-all clean

test:
	@$(MVN) test

coverage:
	@$(MVN) verify
	@echo "Coverage report: target/site/jacoco/index.html"

verify:
	@$(MVN) clean verify

install:
	@$(MVN) clean install

cloud-test: install
	@$(MVN) -f cloud/pom.xml test

cloud-coverage: install
	@$(MVN) -f cloud/pom.xml verify
	@echo "Cloud coverage report: cloud/target/site/jacoco/index.html"

cloud-verify: install
	@$(MVN) -f cloud/pom.xml clean verify

verify-all: cloud-verify

clean:
	@$(MVN) clean
	@$(MVN) -f cloud/pom.xml clean
