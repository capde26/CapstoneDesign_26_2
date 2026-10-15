#!/bin/bash
set -euo pipefail

systemctl enable --now amazon-ssm-agent

dnf install -y docker

install -d -m 0755 /etc/docker

printf '%s\n' '{"log-driver":"json-file","log-opts":{"max-size":"10m","max-file":"3"}}' > /etc/docker/daemon.json

systemctl enable --now docker

install -d -m 0750 /opt/capstone-gallery