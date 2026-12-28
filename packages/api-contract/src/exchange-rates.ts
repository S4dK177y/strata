import { CurrencyCodeSchema, ExchangeRateMapSchema, IsoDateTimeSchema, z } from "./common";

export const ExchangeRatesQuerySchema = z
  .object({
    base: CurrencyCodeSchema.optional().openapi({
      param: { name: "base", in: "query" },
      example: "RUB",
      description: "Target base currency ISO 4217 code (defaults to profile base_currency)",
    }),
  })
  .openapi("ExchangeRatesQuery");
export type ExchangeRatesQuery = z.infer<typeof ExchangeRatesQuerySchema>;

export const ExchangeRatesResponseSchema = z
  .object({
    base_currency: CurrencyCodeSchema,
    rates_micro: ExchangeRateMapSchema,
    updated_at: IsoDateTimeSchema,
    source: z.enum(["open_er_api", "cbr_daily", "cache"]),
  })
  .openapi("ExchangeRatesResponse");
export type ExchangeRatesResponse = z.infer<typeof ExchangeRatesResponseSchema>;
