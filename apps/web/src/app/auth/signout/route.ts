import { revalidatePath } from "next/cache";
import { NextResponse, type NextRequest } from "next/server";
import { createCookieSupabaseClient } from "@/lib/supabase/server";

export async function POST(request: NextRequest) {
  const supabase = await createCookieSupabaseClient();

  if (supabase) {
    const { data: claimsData } = await supabase.auth.getClaims();
    if (claimsData?.claims) {
      await supabase.auth.signOut({ scope: "local" });
    }
  }

  const forwardedHost = request.headers.get("x-forwarded-host")?.split(",")[0]?.trim();
  const host = forwardedHost || request.headers.get("host");
  const forwardedProto = request.headers.get("x-forwarded-proto")?.split(",")[0]?.trim();
  const proto = forwardedProto || request.nextUrl.protocol.replace(":", "") || "http";
  const redirectTarget = host
    ? new URL("/login", `${proto}://${host}`)
    : new URL("/login", request.url);

  revalidatePath("/", "layout");
  return NextResponse.redirect(redirectTarget, {
    status: 303,
  });
}
