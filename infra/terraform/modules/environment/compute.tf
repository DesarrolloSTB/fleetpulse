# Environment module, compute tier (FTW-48): the replicas of one environment
# behind the shared ALB.
#
#   host rule on the HTTPS listener -> target group -> Auto Scaling group
#   (one replica per AZ) -> Caddy :80 on each replica -> the compose stack
#
# Each replica runs the whole application stack (Keycloak, api-gateway,
# core-api, gps-gateway, assistant, n8n, fleet-app, Caddy) from
# infra/compose.<env>.yaml + infra/compose.aws.yaml, with the data services
# replaced by RDS, ElastiCache and Atlas. A systemd timer on every replica
# pulls the branch and the images every few minutes, so a push to `test`
# (QA) or `main` (PROD) reaches all replicas without AWS credentials in CI.

data "aws_ami" "al2023" {
  most_recent = true
  owners      = ["amazon"]

  filter {
    name   = "name"
    values = ["al2023-ami-2023*-x86_64"]
  }

  filter {
    name   = "state"
    values = ["available"]
  }
}

# The AWS Learner Lab does not allow creating IAM roles; LabInstanceProfile
# (LabRole) already carries AmazonSSMManagedInstanceCore, SSM parameter reads
# and DynamoDB/SQS access. On a regular account, replace it with a role scoped
# to /fleetpulse/<env>/*, this environment's queue and table.
data "aws_iam_instance_profile" "replica" {
  name = var.instance_profile_name
}

resource "aws_lb_target_group" "this" {
  # Not "-tg": fleetpulse-qa-tg belongs to the hand-made single-host ALB.
  name                 = "${local.name}-app"
  port                 = 80
  protocol             = "HTTP"
  target_type          = "instance"
  vpc_id               = var.vpc_id
  deregistration_delay = 30

  health_check {
    path                = "/actuator/health"
    matcher             = "200"
    interval            = 15
    timeout             = 5
    healthy_threshold   = 2
    unhealthy_threshold = 3
  }

  # Keycloak keeps the login flow in the memory of one replica; stickiness
  # keeps a browser on the same replica for the whole flow. User sessions
  # themselves persist in PostgreSQL (Keycloak 26 persistent sessions).
  stickiness {
    type            = "lb_cookie"
    cookie_duration = 86400
    enabled         = true
  }

  lifecycle {
    create_before_destroy = true
  }
}

resource "aws_lb_listener_rule" "forward" {
  listener_arn = var.https_listener_arn
  priority     = var.listener_priority

  action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.this.arn
  }

  condition {
    host_header {
      values = var.hostnames
    }
  }
}

# The Cloudflare of the course domain calls the ALB on port 80 (FTW-227): these hosts skip the
# redirect to HTTPS, or the browser would loop.
data "aws_lb_listener" "https" {
  arn = var.https_listener_arn
}

data "aws_lb_listener" "http" {
  load_balancer_arn = data.aws_lb_listener.https.load_balancer_arn
  port              = 80
}

resource "aws_lb_listener_rule" "http_forward" {
  count = length(var.http_hostnames) > 0 ? 1 : 0

  listener_arn = data.aws_lb_listener.http.arn
  priority     = var.listener_priority

  action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.this.arn
  }

  condition {
    host_header {
      values = var.http_hostnames
    }
  }
}

# Installed apps and trackers keep calling the previous host: its API and login are not redirected.
resource "aws_lb_listener_rule" "api_forward" {
  count = length(var.api_hostnames) > 0 ? 1 : 0

  listener_arn = var.https_listener_arn
  priority     = var.listener_priority - 1

  action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.this.arn
  }

  condition {
    host_header {
      values = var.api_hostnames
    }
  }

  condition {
    path_pattern {
      values = ["/api/*", "/auth/*", "/ws*", "/actuator/health"]
    }
  }
}

# API Gateway sends its own host name, not the one of the environment, so this rule matches the path only.
resource "aws_lb_listener_rule" "internal_forward" {
  count = var.internal_listener_arn != null ? 1 : 0

  listener_arn = var.internal_listener_arn
  priority     = var.listener_priority

  action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.this.arn
  }

  condition {
    path_pattern {
      values = ["/api/*", "/assistant/*"]
    }
  }
}

# Pages of the other hosts -> hostnames[0], at the ALB. 302: browsers must not remember it after a rollback.
resource "aws_lb_listener_rule" "redirect" {
  count = length(var.redirect_hostnames) > 0 ? 1 : 0

  listener_arn = var.https_listener_arn
  priority     = var.listener_priority + 1

  action {
    type = "redirect"

    redirect {
      host        = var.hostnames[0]
      port        = "443"
      protocol    = "HTTPS"
      status_code = "HTTP_302"
    }
  }

  condition {
    host_header {
      values = var.redirect_hostnames
    }
  }
}

# Fixed address of the GPS trackers: Cloudflare and the ALB only carry HTTP. The replica takes it in
# fleetpulse-sync, because Terraform cannot attach it to an instance of the Auto Scaling group.
resource "aws_eip" "gps" {
  domain = "vpc"
  tags   = { Name = "${local.name}-gps" }
}

resource "aws_launch_template" "replica" {
  name_prefix   = "${local.name}-replica-"
  image_id      = data.aws_ami.al2023.id
  instance_type = var.instance_type

  iam_instance_profile {
    arn = data.aws_iam_instance_profile.replica.arn
  }

  vpc_security_group_ids = [aws_security_group.ec2.id]

  user_data = base64encode(templatefile("${path.module}/user_data.sh.tftpl", {
    env        = var.env
    region     = var.region
    repo_url   = var.repo_url
    git_branch = var.git_branch
    gps_eip_id = aws_eip.gps.allocation_id
  }))

  # IMDSv2 only. Hop limit 2 lets the containers (core-api's AWS SDK for
  # DynamoDB/SQS) reach the instance credentials through the Docker bridge.
  metadata_options {
    http_endpoint               = "enabled"
    http_tokens                 = "required"
    http_put_response_hop_limit = 2
  }

  block_device_mappings {
    device_name = "/dev/xvda"

    ebs {
      volume_size = var.root_volume_size
      volume_type = "gp3"
      # Learner Lab's voclabs role cannot use the aws/ebs KMS key; encrypted EBS launches fail with Client.InternalError.
      encrypted             = false
      delete_on_termination = true
    }
  }

  tag_specifications {
    resource_type = "instance"
    tags = {
      Name        = "${local.name}-replica"
      Environment = var.env
      Role        = "backend-replica"
    }
  }

  tag_specifications {
    resource_type = "volume"
    tags = {
      Name        = "${local.name}-replica"
      Environment = var.env
    }
  }
}

resource "aws_autoscaling_group" "replicas" {
  name                = "${local.name}-replicas"
  vpc_zone_identifier = var.public_subnet_ids
  target_group_arns   = [aws_lb_target_group.this.arn]

  min_size         = var.replicas
  max_size         = var.replicas
  desired_capacity = var.replicas

  # EC2 by default: a replica waiting for MONGODB_URI or the Docker Hub token
  # is kept (the ALB just does not route to it) instead of being replaced in
  # a loop. Switch to ELB once the environment is configured.
  health_check_type         = var.asg_health_check_type
  health_check_grace_period = 900

  launch_template {
    id      = aws_launch_template.replica.id
    version = aws_launch_template.replica.latest_version
  }

  # No instance_refresh: the Learner Lab SCP denies
  # autoscaling:StartInstanceRefresh. Image and .env changes need no new
  # instance (fleetpulse-sync picks them up every 5 minutes). After a change to
  # the launch template (user data, AMI, size), terminate the replicas one by
  # one and the ASG relaunches them from the latest version:
  #   aws autoscaling terminate-instance-in-auto-scaling-group   #     --no-should-decrement-desired-capacity --instance-id <id>

  tag {
    key                 = "Name"
    value               = "${local.name}-replica"
    propagate_at_launch = true
  }

  tag {
    key                 = "Environment"
    value               = var.env
    propagate_at_launch = true
  }

  tag {
    key                 = "Role"
    value               = "backend-replica"
    propagate_at_launch = true
  }

  # The replicas read their .env from SSM at boot.
  depends_on = [
    aws_ssm_parameter.plain,
    aws_ssm_parameter.secret,
    aws_ssm_parameter.automation,
    aws_ssm_parameter.mongodb_uri,
    aws_ssm_parameter.dockerhub_username,
    aws_ssm_parameter.dockerhub_token,
  ]
}
