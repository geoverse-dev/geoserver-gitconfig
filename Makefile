SHELL := /bin/bash
.DEFAULT_GOAL := verify
JAVA_HOME_OVERRIDE ?= $(shell dirname "$$(dirname "$$(readlink -f "$$(command -v javac)")")")
MVN := JAVA_HOME="$(JAVA_HOME_OVERRIDE)" mvn

.PHONY: setup test coverage verify install cloud-test cloud-coverage cloud-verify verify-all clean

# Create the local credential template without overwriting an existing setup.
setup:
	@if [ -L .env ] || { [ -e .env ] && [ ! -f .env ]; }; then echo 'Expected a regular local .env file'; exit 1; fi; \
	if [ ! -e .env ]; then (umask 077; cp -n .env.example .env); fi; \
	chmod 600 .env
	@echo 'Local .env ready. Configure credentials there and inject them through your deployment environment.'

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
