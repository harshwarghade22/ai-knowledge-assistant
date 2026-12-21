# Deploying to AWS

One EC2 server runs the whole stack in Docker Compose. Caddy serves the Angular app, gets the HTTPS certificate
and forwards `/api` to the backend. Uploaded files go to S3, secrets live in SSM Parameter Store, and images are
stored in ECR. GitHub Actions tests every push to `main`, builds the images and tells the server to update itself
through SSM. There is no SSH and no AWS keys are stored anywhere.

```
Browser ──HTTPS──► EC2 (c7i-flex.large, Docker Compose)
                    ├── web (Caddy + Angular)  :80/:443, the only open ports
                    ├── api       ─┐
                    ├── worker    ─┼── postgres (pgvector), redis, rabbitmq, ollama (embeddings)
                    │              └── S3 (documents, via the server's IAM role) · Gemini (answers)
GitHub Actions ──OIDC──► ECR (images) + SSM Run Command ──► deploy.sh on the server
```

Server: c7i-flex.large (2 vCPU, 4 GB RAM, x86). It is on the list of instance types allowed on the AWS **Free plan**
(t3a.medium is not). Usage is paid from the account's credits: check the hourly price for your region on the EC2
pricing page, add about $2.5 a month for the 30 GB disk and $3.6 for the public IP, and stop the server when you
are not using it to make the credits last.

## One-time setup

No CloudShell (new accounts sometimes can't open it)? Follow [CONSOLE-SETUP.md](CONSOLE-SETUP.md) instead: the same steps in the AWS console.

Use a **personal** AWS account. Run the commands in **AWS CloudShell** (the `>_` icon in the AWS console):
it is already logged in and has the AWS CLI, so nothing is installed on your laptop.

### 0. Budget alert

Billing → Budgets → Create budget → "Monthly cost budget", e.g. $40, with an email alert. Do this first.

### 1. Names used below

```bash
export AWS_REGION=ap-south-1
export ACCOUNT_ID=$(aws sts get-caller-identity --query Account --output text)
export BUCKET=querty-documents-$ACCOUNT_ID
export GITHUB_OWNER=harshwarghade22 GITHUB_REPO=ai-knowledge-assistant
git clone https://github.com/$GITHUB_OWNER/$GITHUB_REPO.git && cd $GITHUB_REPO/infra/aws
fill() { sed -e "s/ACCOUNT_ID/$ACCOUNT_ID/g; s/REGION/$AWS_REGION/g; s/BUCKET/$BUCKET/g; s/GITHUB_OWNER/$GITHUB_OWNER/g; s/GITHUB_REPO/$GITHUB_REPO/g; s/INSTANCE_ID/${INSTANCE_ID:-}/g" "$1"; }
```

CloudShell forgets variables when it times out. If a later step fails with empty names, run this block again.

### 2. S3 bucket and image repositories

```bash
aws s3api create-bucket --bucket $BUCKET --region $AWS_REGION --create-bucket-configuration LocationConstraint=$AWS_REGION
for repo in querty-assistant querty-frontend; do
  aws ecr create-repository --repository-name $repo --region $AWS_REGION
  aws ecr put-lifecycle-policy --repository-name $repo --region $AWS_REGION --lifecycle-policy-text \
    '{"rules":[{"rulePriority":1,"description":"keep last 5","selection":{"tagStatus":"any","countType":"imageCountMoreThan","countNumber":5},"action":{"type":"expire"}}]}'
done
```

New buckets block public access by default. Keep it that way: the app reads and writes files through its IAM role.

### 3. Server role

```bash
aws iam create-role --role-name querty-ec2 --assume-role-policy-document \
  '{"Version":"2012-10-17","Statement":[{"Effect":"Allow","Principal":{"Service":"ec2.amazonaws.com"},"Action":"sts:AssumeRole"}]}'
aws iam put-role-policy --role-name querty-ec2 --policy-name querty-app --policy-document "$(fill ec2-role-policy.json)"
aws iam attach-role-policy --role-name querty-ec2 --policy-arn arn:aws:iam::aws:policy/AmazonSSMManagedInstanceCore
aws iam create-instance-profile --instance-profile-name querty-ec2
aws iam add-role-to-instance-profile --instance-profile-name querty-ec2 --role-name querty-ec2
```

### 4. Server

```bash
SG=$(aws ec2 create-security-group --group-name querty-web --description "HTTP and HTTPS only" --query GroupId --output text)
aws ec2 authorize-security-group-ingress --group-id $SG --ip-permissions \
  'IpProtocol=tcp,FromPort=80,ToPort=80,IpRanges=[{CidrIp=0.0.0.0/0}]' 'IpProtocol=tcp,FromPort=443,ToPort=443,IpRanges=[{CidrIp=0.0.0.0/0}]'

AMI=$(aws ssm get-parameter --name /aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-x86_64 --query Parameter.Value --output text)
sleep 10   # the new instance profile takes a few seconds to become usable
export INSTANCE_ID=$(aws ec2 run-instances --image-id $AMI --instance-type c7i-flex.large \
  --security-group-ids $SG --iam-instance-profile Name=querty-ec2 \
  --block-device-mappings 'DeviceName=/dev/xvda,Ebs={VolumeSize=30,VolumeType=gp3}' \
  --metadata-options HttpTokens=required,HttpPutResponseHopLimit=2 \
  --user-data "$(fill user-data.sh)" \
  --tag-specifications 'ResourceType=instance,Tags=[{Key=Name,Value=querty}]' \
  --query 'Instances[0].InstanceId' --output text)
echo $INSTANCE_ID

ALLOC=$(aws ec2 allocate-address --query AllocationId --output text)
aws ec2 wait instance-running --instance-ids $INSTANCE_ID
aws ec2 associate-address --instance-id $INSTANCE_ID --allocation-id $ALLOC
export IP=$(aws ec2 describe-addresses --allocation-ids $ALLOC --query 'Addresses[0].PublicIp' --output text)
echo "Site: https://${IP//./-}.sslip.io"
```

- No SSH port is open. To get a shell on the server, use EC2 → Instances → Connect → **Session Manager**.
- `HttpPutResponseHopLimit=2` lets the containers reach the server's IAM role. With the default of 1, S3 uploads fail with "Unable to load credentials".
- The Elastic IP keeps the address, and therefore the sslip.io name, the same across restarts.

### 5. Secrets and settings

Everything under `/querty/prod/` becomes an environment variable on the server (see `deploy.sh`).

```bash
put() { aws ssm put-parameter --name "/querty/prod/$1" --value "$2" --type "${3:-SecureString}" --overwrite > /dev/null; }
put JWT_SECRET "$(openssl rand -base64 48 | tr -d '\n')"
put DB_PASSWORD "$(openssl rand -hex 24)"
put RABBITMQ_PASSWORD "$(openssl rand -hex 24)"
put GEMINI_API_KEY "paste-a-new-gemini-key-here"
put SITE_ADDRESS "${IP//./-}.sslip.io" String
put STORAGE_BUCKET "$BUCKET" String
put REGISTRATION_ENABLED "true" String     # only until the demo accounts exist (step 8)
```

Create a **new** Gemini key for production at https://aistudio.google.com/apikey, separate from your local one.

### 6. Let GitHub Actions deploy

```bash
aws iam create-open-id-connect-provider --url https://token.actions.githubusercontent.com --client-id-list sts.amazonaws.com
aws iam create-role --role-name querty-github-deploy --assume-role-policy-document "$(fill github-trust-policy.json)"
aws iam put-role-policy --role-name querty-github-deploy --policy-name deploy --policy-document "$(fill github-deploy-policy.json)"
echo "AWS_ROLE_ARN=arn:aws:iam::$ACCOUNT_ID:role/querty-github-deploy  EC2_INSTANCE_ID=$INSTANCE_ID  AWS_REGION=$AWS_REGION"
```

Only workflows running on `main` of this repository can use the role (see `github-trust-policy.json`).

On GitHub, go to repo → Settings → Secrets and variables → Actions → **Variables** tab, and add the three values
printed above: `AWS_ROLE_ARN`, `EC2_INSTANCE_ID` and `AWS_REGION`. They are not secrets.

### 7. First deploy

GitHub → Actions → **deploy** → Run workflow (branch `main`). It runs the tests, pushes the images and deploys,
in about 10 minutes. The first start also downloads the embedding model, so give it a few more minutes.
Then open `https://<ip-with-dashes>.sslip.io`.

### 8. Demo accounts, then close sign-up

1. On the site, register **your own** account, create a workspace "Demo", and upload the sample documents.
   Use only public or made-up documents: questions and excerpts go to Gemini's free tier.
2. Register the demo account (e.g. `demo@querty.dev` with a strong password) and add it to "Demo" as **MEMBER**.
3. Close sign-up and redeploy:
   ```bash
   aws ssm put-parameter --name /querty/prod/REGISTRATION_ENABLED --value false --type String --overwrite
   ```
   Then run the **deploy** workflow again.
4. Put the demo login in the main README.

## Day to day

- **Deploy:** push to `main`. Pushes to other branches and PRs only run the tests.
- **Logs:** Session Manager shell on the server, then `cd /opt/querty/infra/aws && sudo docker compose -f docker-compose.prod.yml logs -f api`.
- **Change a secret:** `put` it again in SSM, then rerun the deploy workflow.
- **Pause:** stopping the instance stops the server charge. The Elastic IP still costs about $3.6 a month while the instance is stopped.
- **Delete everything:** terminate the instance; release the Elastic IP; delete the security group, the S3 bucket,
  the two ECR repositories, the `/querty/prod/*` parameters, the two IAM roles and the instance profile.

## Shortcuts

- Database, queue and Redis share one server, and there are no backups yet. Add a nightly `pg_dump` to S3 before keeping data you care about.
- Members of the demo workspace can upload files.
