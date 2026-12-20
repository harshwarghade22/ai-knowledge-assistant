#!/bin/bash
# EC2 first boot (Amazon Linux 2023): Docker, Compose, git, 2 GB swap, and the repo in /opt/querty.
set -euxo pipefail
dnf install -y docker git
systemctl enable --now docker

mkdir -p /usr/local/lib/docker/cli-plugins
curl -fsSL "https://github.com/docker/compose/releases/latest/download/docker-compose-linux-$(uname -m)" \
  -o /usr/local/lib/docker/cli-plugins/docker-compose
chmod +x /usr/local/lib/docker/cli-plugins/docker-compose

# Swap as a safety net: 4 GB RAM is enough day to day, but Java start-up and Ollama can spike
fallocate -l 2G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
echo '/swapfile none swap defaults 0 0' >> /etc/fstab

git clone https://github.com/GITHUB_OWNER/GITHUB_REPO.git /opt/querty
