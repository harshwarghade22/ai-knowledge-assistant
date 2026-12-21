# One-time setup in the AWS console

These are the same steps as in [README.md](README.md), done by clicking through the AWS console, for when CloudShell
is not available. Keep the region **Asia Pacific (Mumbai) ap-south-1** selected (top right) throughout.

## 0. Before you start

- **Budget:** Billing and Cost Management → Budgets → Create budget → Monthly cost budget, $40, with your email.
- **Your values.** Write these down; the policy files need them:

  | Placeholder | Value |
  | --- | --- |
  | `ACCOUNT_ID` | 12-digit number in the account menu (top right) |
  | `REGION` | `ap-south-1` |
  | `BUCKET` | `querty-documents-<ACCOUNT_ID>` |
  | `GITHUB_OWNER` / `GITHUB_REPO` | `harshwarghade22` / `ai-knowledge-assistant` |
  | `INSTANCE_ID` | you get it in step 5 |

- The GitHub repository must be **public**, because the server clones it without a password.

## 1. S3 bucket for documents

S3 → Create bucket → name `querty-documents-<ACCOUNT_ID>` → keep **Block all public access** on → Create.

Delete any test buckets you made earlier.

## 2. Image repositories (ECR)

Elastic Container Registry → Create repository, twice: **private**, names `querty-assistant` and `querty-frontend`.

For each one: open it → Lifecycle policy → Create rule → priority `1`, tag status **Any**,
match criteria **Image count more than** `5` → Save. This keeps only the last 5 images.

## 3. Server role

1. IAM → Policies → Create policy → **JSON** tab. Paste `ec2-role-policy.json`, replacing `BUCKET`, `REGION` and
   `ACCOUNT_ID` with your values. Name it `querty-app` → Create.
2. IAM → Roles → Create role → Trusted entity **AWS service**, use case **EC2** → Next.
   Tick `querty-app` and `AmazonSSMManagedInstanceCore` → Next → name `querty-ec2` → Create.

## 4. Firewall (security group)

EC2 → Security Groups → Create security group → name `querty-web`, description "HTTP and HTTPS only".
Add two inbound rules: **HTTP** from `Anywhere-IPv4` and **HTTPS** from `Anywhere-IPv4`. Do not add SSH. → Create.

## 5. Server

EC2 → Instances → **Launch instances**:

| Setting | Value |
| --- | --- |
| Name | `querty` |
| AMI | **Amazon Linux 2023** (64-bit x86) |
| Instance type | `c7i-flex.large` (it should show **Free tier eligible**) |
| Key pair | **Proceed without a key pair** (we use Session Manager, not SSH) |
| Network settings → Firewall | **Select existing security group** → `querty-web` |
| Storage | `30` GiB, `gp3` |
| Advanced details → IAM instance profile | `querty-ec2` |
| Advanced details → Metadata version | **V2 only (token required)** |
| Advanced details → Metadata response hop limit | `2` (the containers need this to use the server's role) |
| Advanced details → User data | paste `user-data.sh`, replacing `GITHUB_OWNER/GITHUB_REPO` |

Launch. Note the **instance ID** (`i-...`).

Then EC2 → Elastic IPs → **Allocate Elastic IP address** → Allocate → Actions → **Associate** → instance `querty`.
Note the IP: your site will be `https://<ip with dashes>.sslip.io`, e.g. `13.233.1.2` → `13-233-1-2.sslip.io`.

**Check after 3–5 minutes:** Systems Manager → Fleet Manager should list the instance as **Online**.
Then select it → Node actions → Connect → **Start terminal session**, and run `ls /opt/querty`.
You should see the repository files. If you don't, run `sudo cat /var/log/cloud-init-output.log` and send me the end of it.

## 6. Secrets and settings

Systems Manager → Parameter Store → **Create parameter**, once per row. Use the full name, including `/querty/prod/`.

| Name | Type | Value |
| --- | --- | --- |
| `/querty/prod/JWT_SECRET` | SecureString | a random value (see below) |
| `/querty/prod/DB_PASSWORD` | SecureString | a random value |
| `/querty/prod/RABBITMQ_PASSWORD` | SecureString | a random value |
| `/querty/prod/GEMINI_API_KEY` | SecureString | a **new** key from https://aistudio.google.com/apikey |
| `/querty/prod/SITE_ADDRESS` | String | `<ip with dashes>.sslip.io` |
| `/querty/prod/STORAGE_BUCKET` | String | `querty-documents-<ACCOUNT_ID>` |
| `/querty/prod/REGISTRATION_ENABLED` | String | `true` (only until step 9) |
| `/querty/prod/GEMINI_CHAT_MODEL` | String | optional; default `gemini-flash-lite-latest` (fast on the free tier; `gemini-flash-latest` took 30+ s per answer when tested) |

Random values: run this in PowerShell, once per secret, and paste the output. Nothing is saved anywhere.

```powershell
$b = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); ($b | ForEach-Object { $_.ToString('x2') }) -join ''
```

## 7. Let GitHub Actions deploy

If IAM → Identity providers says "Feature unavailable … activate advanced features", **do not activate**.
It needs the paid plan, cannot be undone, and removes spending limits. Use a deploy-only IAM user with an access key instead.

1. IAM → Policies → Create policy → **JSON** → paste `github-deploy-policy.json`, replacing `REGION`, `ACCOUNT_ID` and
   `INSTANCE_ID` → name `querty-github-deploy` → Create.
2. IAM → IAM users → Create user → name `querty-github-deploy`, **no** console access → Next →
   **Attach policies directly** → tick `querty-github-deploy` → Create user.
3. Open the user → Security credentials → **Create access key** → use case "Application running outside AWS" →
   copy the access key ID and secret. The secret is shown only once.
4. GitHub → repo → Settings → Secrets and variables → Actions:
   - **Secrets** tab → New repository secret: `AWS_ACCESS_KEY_ID` and `AWS_SECRET_ACCESS_KEY`
   - **Variables** tab → New repository variable: `EC2_INSTANCE_ID` = `i-...` and `AWS_REGION` = `ap-south-1`

The key can only push the two images and run the deploy command on this one server. Keep it only in GitHub
secrets, and delete or rotate it (Security credentials → Actions → Deactivate/Delete) if it is ever exposed.

If your account does have Identity providers, the OIDC role in [README.md](README.md) step 6 is better (no stored key):
set the `AWS_ROLE_ARN` variable instead of the two secrets.

## 8. First deploy

GitHub → Actions → **deploy** → Run workflow (branch `main`). It runs the tests, pushes the images and deploys,
in about 10–15 minutes. The first start also downloads the embedding model, so give it a few more minutes.
Then open `https://<ip with dashes>.sslip.io`.

## 9. Demo accounts, then close sign-up

1. Register your own account, create a workspace "Demo", and upload only public or made-up documents.
2. Register the demo account and add it to "Demo" as **MEMBER**.
3. Parameter Store → `/querty/prod/REGISTRATION_ENABLED` → Edit → `false`. Then run the **deploy** workflow again.

Day-to-day operations (logs, pausing, deleting everything) are in [README.md](README.md#day-to-day).
