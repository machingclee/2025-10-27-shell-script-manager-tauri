import { BaseQueryFn } from "@reduxjs/toolkit/query";
import type { RootState } from "../../store";
import { toast } from "@/hooks/use-toast";

// Helper to get backend URL from Redux state
function getBackendUrl(getState: () => unknown): string {
    const state = getState() as RootState;
    const port = state.config.backendPort;
    return `http://localhost:${port}`;
}

export interface HttpQueryArgs {
    url: string;
    method?: "GET" | "POST" | "PUT" | "DELETE" | "PATCH";
    body?: any;
    params?: Record<string, string>;
    /**
     * Statuses whose error body carries an `errorMessage` but which the user
     * must not see as a destructive toast. `historyApi` passes `[409]`: pressing
     * Cmd+Z on an empty undo stack is a quiet no-op, not a failure.
     */
    silentStatuses?: number[];
}

export interface HttpQueryError {
    status: number;
    data: string | object;
}

export const httpBaseQuery = (): BaseQueryFn<HttpQueryArgs, unknown, HttpQueryError> => {
    return async ({ url, method = "GET", body, params, silentStatuses }, api) => {
        try {
            // Get dynamic backend URL from Redux state
            const backendUrl = getBackendUrl(api.getState);

            // Build URL with query params if provided
            const fullUrl = new URL(`${backendUrl}${url}`);
            if (params) {
                Object.entries(params).forEach(([key, value]) => {
                    fullUrl.searchParams.append(key, value);
                });
            }

            const response = await fetch(fullUrl.toString(), {
                method,
                headers: {
                    "Content-Type": "application/json",
                },
                body: body ? JSON.stringify(body) : undefined,
            });

            if (!response.ok) {
                const errorText = await response.text();
                let errorData = errorText || response.statusText;
                const silent = silentStatuses?.includes(response.status) ?? false;

                // Try to parse error response as JSON to get errorMessage
                try {
                    const errorJson = JSON.parse(errorText);
                    errorData = errorJson;

                    // Only show toast if errorMessage field exists
                    if (errorJson.errorMessage && !silent) {
                        toast({
                            variant: "destructive",
                            title: "Error",
                            description: errorJson.errorMessage,
                        });
                    }
                } catch {
                    // If not JSON, don't show toast
                }

                return {
                    error: {
                        status: response.status,
                        data: errorData,
                    },
                };
            }

            // Parse JSON response for non-DELETE requests
            if (method !== "DELETE") {
                const data = (await response.json()) as { result: any; success: boolean };
                return { data: data.result };
            }

            // For DELETE, return empty data
            return { data: undefined };
        } catch (error) {
            // Handle network errors - don't show toast
            const errorMessage = error instanceof Error ? error.message : String(error);

            return {
                error: {
                    status: 0,
                    data: errorMessage,
                },
            };
        }
    };
};
