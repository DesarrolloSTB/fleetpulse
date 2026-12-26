import { useState } from "react";
import { useMutationState } from "@tanstack/react-query";
import { Button, Loader } from "@fleetpulse/ui";
import { ApiError } from "../../services/apiClient";
import { cameBackPaid } from "../../services/checkout";
import { TopBar } from "../../shell/TopBar";
import { useVehicleList } from "../vehicles/useVehicleList";
import { CancelSubscription } from "./CancelSubscription";
import { ChangeSubscriptionForm } from "./ChangeSubscriptionForm";
import { StatusNotice } from "./StatusNotice";
import { SubscriptionSummary } from "./SubscriptionSummary";
import { useSubscription } from "./useSubscription";

export function SubscriptionPage({ accessToken }: { accessToken: string }) {
  const subscription = useSubscription(accessToken);
  const vehicles = useVehicleList(accessToken);
  const [changing, setChanging] = useState(false);
  // Any change after the payment, also a cancellation, takes "Payment received" away.
  const changed = useMutationState({ filters: { status: "success" } }).length > 0;
  const mainAdminOnly = subscription.error instanceof ApiError && subscription.error.code === "MAIN_ADMIN_REQUIRED";
  const vehiclesFailed = vehicles.state === "error" || vehicles.state === "unauthorized";
  const retry = () => {
    void subscription.refetch();
    vehicles.retry();
  };

  let content;
  if (subscription.isLoadingError) {
    content = (
      <div className="fp-state">
        <p role="alert">{mainAdminOnly ? "Only the main admin can manage the subscription" : "Could not load the subscription."}</p>
        {!mainAdminOnly && <Button type="button" onClick={retry}>Try again</Button>}
      </div>
    );
  } else if (subscription.isPending || vehicles.state === "loading") {
    content = <Loader label="Loading subscription…" />;
  } else if (vehiclesFailed) {
    content = (
      <div className="fp-state">
        <p role="alert">Could not load the vehicles used by the account.</p>
        <Button type="button" onClick={retry}>Try again</Button>
      </div>
    );
  } else if (!subscription.data) {
    content = (
      <div className="fp-state">
        <p role="status">No subscription found.</p>
      </div>
    );
  } else {
    const current = subscription.data;
    content = (
      <div className="fp-subscription">
        {cameBackPaid() && !changed && (
          <p className="fp-subscription__notice" role="status">Payment received. The change shows here in a few seconds.</p>
        )}
        <StatusNotice accessToken={accessToken} subscription={current} />
        <SubscriptionSummary subscription={current} usedVehicles={vehicles.rows.length}>
          {current.status !== "CANCELED" && !changing && (
            // With a payment pending, the main button is "Pay now".
            <Button type="button" variant={current.status === "ACTIVE" ? "primary" : "secondary"} onClick={() => setChanging(true)}>
              Change plan or vehicles
            </Button>
          )}
        </SubscriptionSummary>
        {current.status !== "CANCELED" && (
          <>
            {changing && <ChangeSubscriptionForm accessToken={accessToken} subscription={current} />}
            <CancelSubscription accessToken={accessToken} />
          </>
        )}
      </div>
    );
  }

  return (
    <>
      <TopBar title="Subscription" />
      <div className="fp-content">{content}</div>
    </>
  );
}
