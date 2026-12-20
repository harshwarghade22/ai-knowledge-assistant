#!/usr/bin/env bash
# Runs on the EC2 server (sent by the deploy workflow through SSM): fetch secrets, pull the images, restart.
# Usage: deploy.sh <image-tag>
set -euo pipefail
cd "$(dirname "$0")"

TAG="$1"
REGION="${AWS_REGION:-ap-south-1}"
ACCOUNT=$(aws sts get-caller-identity --query Account --output text)
REGISTRY="$ACCOUNT.dkr.ecr.$REGION.amazonaws.com"

# Secrets and settings from SSM Parameter Store (/querty/prod/NAME = value) into .env, readable by root only
umask 077
aws ssm get-parameters-by-path --region "$REGION" --path /querty/prod/ --with-decryption \
    --query 'Parameters[].[Name,Value]' --output text \
  | awk -F'\t' '{ sub(".*/", "", $1); print $1 "=" $2 }' > .env
{
  echo "AWS_REGION=$REGION"
  echo "ECR_REGISTRY=$REGISTRY"
  echo "IMAGE_TAG=$TAG"
} >> .env

aws ecr get-login-password --region "$REGION" | docker login --username AWS --password-stdin "$REGISTRY"
docker compose -f docker-compose.prod.yml --env-file .env pull --quiet
docker compose -f docker-compose.prod.yml --env-file .env up -d --remove-orphans
docker image prune -f
echo "Deployed $TAG"
