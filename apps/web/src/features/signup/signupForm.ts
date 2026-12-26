import type { ChangeEvent } from "react";

export interface SignupForm {
  accountName: string;
  adminName: string;
  email: string;
  password: string;
  terms: boolean;
  phoneVehicles: number;
  gpsVehicles: number;
  contactPhone: string;
  city: string;
}

export type Bind = (name: Exclude<keyof SignupForm, "terms">) => {
  name: Exclude<keyof SignupForm, "terms">;
  value: SignupForm[Exclude<keyof SignupForm, "terms">];
  onChange: (event: ChangeEvent<HTMLInputElement>) => void;
};
