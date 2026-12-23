# QA failover drill

Use the QA account and region in both terminals. Start in the repository root.
In the first terminal, enter `infra/terraform/envs/qa`. Set `replicas = 2` in
the local `terraform.tfvars`. Review the plan before applying it.

```bash
terraform plan -out=failover.plan
terraform apply failover.plan
asg=$(terraform output -raw asg_name)
gps=$(terraform output -raw gps_public_ip)
tg=$(aws autoscaling describe-auto-scaling-groups --auto-scaling-group-names "$asg" \
  --query 'AutoScalingGroups[0].TargetGroupARNs[0]' --output text)
```

Run both checks. Match instance IDs across the outputs. Wait for two healthy
targets in two different availability zones before stopping either one.

```bash
aws elbv2 describe-target-health --target-group-arn "$tg" \
  --query 'TargetHealthDescriptions[].[Target.Id,TargetHealth.State]' --output table
aws autoscaling describe-auto-scaling-groups --auto-scaling-group-names "$asg" \
  --query 'AutoScalingGroups[0].Instances[].[InstanceId,AvailabilityZone]' --output table
```

In the second terminal, run `infra/scripts/failover-test.sh` from the repository
root. Wait for the first 200. In the first terminal, identify the GPS owner.
Confirm it is one of the two healthy targets, then stop it.

```bash
owner=$(aws ec2 describe-addresses --public-ips "$gps" --query 'Addresses[0].InstanceId' --output text)
aws ec2 stop-instances --instance-ids "$owner"
```

Requests may fail until the load balancer drops the stopped target. Expect 200
from the surviving gateway. Auto Scaling should launch a replacement.
Repeat the target checks and check the GPS address separately.

```bash
aws ec2 describe-addresses --public-ips "$gps" --query 'Addresses[].[PublicIp,InstanceId]' --output table
```

Once the address is free, allow up to five minutes for the survivor's next sync.
A stopped instance can retain its address until Auto Scaling terminates it.
Record when the same IP appears on the survivor, even if the HTTP probe has ended.

| Date | Zones | Requests | Failures | Longest failure (s) | GPS move (s) |
| --- | --- | --- | --- | --- | --- |
| | | | | | |

After the test or demo, set `replicas = 1`, run `terraform plan -out=failover.plan`,
review it and run `terraform apply failover.plan`. Check for one healthy target
and confirm that it owns the GPS address after sync.
