import { QueryClient } from "@tanstack/react-query";

// One retry: with three, the user waits almost a minute to see "Try again" (FTW-230).
export const queryClient = new QueryClient({ defaultOptions: { queries: { retry: 1 } } });
