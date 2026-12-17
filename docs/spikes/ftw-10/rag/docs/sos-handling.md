# FleetPulse SOS handling

An SOS is created when a driver presses the panic button or a connected device
reports an emergency event. The alert carries vehicleId, alertType, lat, lng and
the UTC event time; it is always marked as high priority.

The dispatcher on duty must be notified within 60 seconds. The notification
includes the vehicle identifier and the last known position as a map link.
The dispatcher must acknowledge the alert within 5 minutes. If it is not
acknowledged, the alert is escalated to the fleet manager and then to the
operations lead.

An SOS alert is never auto-closed by a rule or by a scheduled job. It can only be
closed by an authorized user after a manual check, and the closing action is
written to the audit log with the user id and a reason. While an SOS is open,
remote engine-stop commands for that vehicle are blocked.
