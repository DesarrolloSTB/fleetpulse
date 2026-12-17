import { useForm } from "react-hook-form";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { createVehicle } from "./api";
import type { NewVehicle } from "./types";

// React Hook Form owns the form until it is sent; the send is a TanStack Query mutation.
export function VehicleForm() {
  const queryClient = useQueryClient();
  const { register, handleSubmit, reset, formState: { errors } } = useForm<NewVehicle>();
  const save = useMutation({
    mutationFn: createVehicle,
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["vehicles"] });
      reset();
    },
  });

  return (
    <form onSubmit={handleSubmit((v) => save.mutate(v))} style={{ display: "grid", gap: 8, maxWidth: 320 }}>
      <h2>Add vehicle (React Hook Form)</h2>
      <input placeholder="Plate ABC-1234" {...register("plate", {
        required: "The plate is required",
        pattern: { value: /^[A-Z]{3}-\d{4}$/, message: "Use the format ABC-1234" },
      })} />
      {errors.plate && <small style={{ color: "#DC2626" }}>{errors.plate.message}</small>}
      <input placeholder="Model" {...register("model", { required: "The model is required" })} />
      {errors.model && <small style={{ color: "#DC2626" }}>{errors.model.message}</small>}
      <button type="submit" disabled={save.isPending}>{save.isPending ? "Saving…" : "Save"}</button>
      {save.isError && <small style={{ color: "#DC2626" }}>{(save.error as Error).message}</small>}
    </form>
  );
}
