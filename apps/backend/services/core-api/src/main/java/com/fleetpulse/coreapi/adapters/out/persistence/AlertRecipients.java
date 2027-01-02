package com.fleetpulse.coreapi.adapters.out.persistence;

/** FTW-257: the emails of the account admins and of the owner of the vehicle {@code v}, as a JSON list. */
final class AlertRecipients {
    static final String SQL = """
            COALESCE((SELECT jsonb_agg(DISTINCT p.email) FROM user_profile p
                      WHERE p.account_id = v.account_id
                        AND (p.role = 'ACCOUNT_ADMIN' OR p.id IN (SELECT user_id FROM vehicle_owner WHERE vehicle_id = v.id))), '[]'::jsonb)
            """;

    private AlertRecipients() {
    }
}
