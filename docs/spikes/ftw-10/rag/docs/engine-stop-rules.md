# FleetPulse engine-stop rules

A remote engine stop is available on Growth and Enterprise plans only. The user
must hold the `fleet:engine:stop` permission; every attempt is written to the
audit log with the driver, vehicle, timestamp and reason.

The command is accepted only when the vehicle speed is below 5 km/h and the
position has been stable for 30 seconds. It is rejected while a trip is active,
while an SOS alert is open, or for vehicles flagged as emergency vehicles.
The driver receives an in-app warning 10 seconds before the stop is applied,
with a 5-second cancel window.

An engine stop never cuts power to the SOS button or to the GPS transmitter.
Restarting the engine requires a normal ignition cycle and is never performed
remotely by the platform.
