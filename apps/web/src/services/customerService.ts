import type { Customer, CustomerInput } from "../model/trips";
import { apiDelete, apiGet, apiPost, apiPut } from "./apiClient";

// Shipment recipients (FTW-199). Only the account admin of Fleet or Business can call them.

/** GET /api/v1/customers. */
export function fetchCustomers(accessToken: string): Promise<Customer[]> {
  return apiGet<Customer[]>("/v1/customers", accessToken);
}

/** POST /api/v1/customers. */
export function createCustomer(accessToken: string, input: CustomerInput): Promise<Customer> {
  return apiPost<Customer>("/v1/customers", accessToken, input);
}

/** PUT /api/v1/customers/{customerId}. */
export function updateCustomer(accessToken: string, id: string, input: CustomerInput): Promise<Customer> {
  return apiPut<Customer>(`/v1/customers/${id}`, accessToken, input);
}

/** DELETE /api/v1/customers/{customerId}. */
export function deleteCustomer(accessToken: string, id: string): Promise<void> {
  return apiDelete<void>(`/v1/customers/${id}`, accessToken);
}
