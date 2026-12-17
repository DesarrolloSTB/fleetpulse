import { create } from "zustand";

// Zustand owns data that lives only in the app: live messages (WebSocket later) and UI state.
// Server data (the vehicle list) is NOT copied here; TanStack Query owns it.
type LiveState = {
  speedById: Record<string, number>;
  selectedId: string | null;
  setSpeed: (id: string, kmh: number) => void;
  select: (id: string) => void;
};

export const useLiveStore = create<LiveState>((set) => ({
  speedById: {},
  selectedId: null,
  setSpeed: (id, kmh) => set((s) => ({ speedById: { ...s.speedById, [id]: kmh } })),
  select: (id) => set({ selectedId: id }),
}));
