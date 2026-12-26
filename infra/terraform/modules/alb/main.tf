# ALB module (FTW-48): one internet-facing Application Load Balancer for QA
# and PROD. TLS ends here with the ACM certificate for fleetpulse.systems and
# *.fleetpulse.systems. Each environment adds its own host-header rule on the
# HTTPS listener (see modules/environment); a request that matches no rule
# gets a plain 404.

resource "aws_lb" "this" {
  name               = "${var.name_prefix}-alb"
  load_balancer_type = "application"
  internal           = false
  security_groups    = [var.security_group_id]
  subnets            = var.subnet_ids

  # WebSocket and SSE (map live view, assistant streaming) stay open for long.
  idle_timeout               = 3600
  drop_invalid_header_fields = true

  tags = { Name = "${var.name_prefix}-alb" }
}

resource "aws_lb_listener" "http" {
  load_balancer_arn = aws_lb.this.arn
  port              = 80
  protocol          = "HTTP"

  default_action {
    type = "redirect"

    redirect {
      port        = "443"
      protocol    = "HTTPS"
      status_code = "HTTP_301"
    }
  }
}

resource "aws_lb_listener" "https" {
  load_balancer_arn = aws_lb.this.arn
  port              = 443
  protocol          = "HTTPS"
  ssl_policy        = "ELBSecurityPolicy-TLS13-1-2-2021-06"
  certificate_arn   = var.certificate_arn

  default_action {
    type = "fixed-response"

    fixed_response {
      content_type = "text/plain"
      message_body = "Not found"
      status_code  = "404"
    }
  }
}

# Entry of the API Gateway VPC Link (FTW-209). sg-alb does not open this port to the internet:
# modules/api adds the only ingress rule, from its VPC Link.
resource "aws_lb_listener" "internal" {
  load_balancer_arn = aws_lb.this.arn
  port              = 8080
  protocol          = "HTTP"

  default_action {
    type = "fixed-response"

    fixed_response {
      content_type = "text/plain"
      message_body = "Not found"
      status_code  = "404"
    }
  }
}
