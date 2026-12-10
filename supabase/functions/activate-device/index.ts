import { serve } from "https://deno.land/std@0.177.0/http/server.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2.45.0";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

async function sha256Hex(input: string): Promise<string> {
  const data = new TextEncoder().encode(input);
  const hash = await crypto.subtle.digest("SHA-256", data);
  return Array.from(new Uint8Array(hash))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }

  try {
    const authHeader = req.headers.get("Authorization");
    if (!authHeader) {
      return new Response(JSON.stringify({ error: "Missing authorization" }), {
        status: 401,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const supabaseUrl = Deno.env.get("SUPABASE_URL")!;
    const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
    const anonKey = Deno.env.get("SUPABASE_ANON_KEY")!;

    const userClient = createClient(supabaseUrl, anonKey, {
      global: { headers: { Authorization: authHeader } },
    });
    const { data: { user }, error: userError } = await userClient.auth.getUser();
    if (userError || !user) {
      return new Response(JSON.stringify({ error: "Unauthorized" }), {
        status: 401,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const { activationKey, deviceCode, hardwareId, deviceName } = await req.json();
    if (!activationKey || !deviceCode || !hardwareId || !deviceName) {
      return new Response(JSON.stringify({ error: "Missing required fields" }), {
        status: 400,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    if (!["MJ-M", "MJ-O", "MJ-L"].includes(deviceCode)) {
      return new Response(JSON.stringify({ error: "Invalid device code" }), {
        status: 400,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const admin = createClient(supabaseUrl, serviceRoleKey);
    const keyHash = await sha256Hex(activationKey.trim());

    const { data: license, error: licErr } = await admin
      .from("licenses")
      .select("*")
      .eq("activation_key_hash", keyHash)
      .single();

    if (licErr || !license || license.status !== "ACTIVE") {
      return new Response(JSON.stringify({ error: "Invalid or inactive license key" }), {
        status: 403,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    if (license.expires_at && new Date(license.expires_at) < new Date()) {
      return new Response(JSON.stringify({ error: "License expired" }), {
        status: 403,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    // Check existing device by hardwareId
    const { data: existingDevice } = await admin
      .from("devices")
      .select("*")
      .eq("hardware_id", hardwareId)
      .maybeSingle();

    if (existingDevice) {
      if (!existingDevice.is_active) {
        return new Response(JSON.stringify({ error: "This device has been revoked" }), {
          status: 403,
          headers: { ...corsHeaders, "Content-Type": "application/json" },
        });
      }
      await admin
        .from("devices")
        .update({ last_verified_at: new Date().toISOString() })
        .eq("id", existingDevice.id);

      return new Response(
        JSON.stringify({
          activated: true,
          deviceCode: existingDevice.device_code,
          verifiedAt: new Date().toISOString(),
        }),
        { status: 200, headers: { ...corsHeaders, "Content-Type": "application/json" } }
      );
    }

    // Enforce max 3 active devices
    const { count } = await admin
      .from("devices")
      .select("id", { count: "exact", head: true })
      .eq("license_id", license.id)
      .eq("is_active", true);

    if ((count ?? 0) >= license.max_devices) {
      await admin.from("audit_logs").insert({
        entity_type: "DEVICE",
        entity_id: hardwareId,
        action: "ACTIVATION_REJECTED_LIMIT",
        reason: "Maximum 3 active devices exceeded",
        user_id: user.id,
        device_code: deviceCode,
      });
      return new Response(
        JSON.stringify({ error: "Maximum 3 devices already activated. Revoke an existing device first." }),
        { status: 403, headers: { ...corsHeaders, "Content-Type": "application/json" } }
      );
    }

    const { error: insertErr } = await admin.from("devices").insert({
      device_code: deviceCode,
      hardware_id: hardwareId,
      device_name: deviceName,
      license_id: license.id,
      activated_by: user.id,
      is_active: true,
    });

    if (insertErr) {
      return new Response(JSON.stringify({ error: insertErr.message }), {
        status: 409,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    await admin.from("audit_logs").insert({
      entity_type: "DEVICE",
      entity_id: hardwareId,
      action: "ACTIVATED",
      new_value: deviceCode,
      user_id: user.id,
      device_code: deviceCode,
    });

    return new Response(
      JSON.stringify({
        activated: true,
        deviceCode,
        verifiedAt: new Date().toISOString(),
      }),
      { status: 200, headers: { ...corsHeaders, "Content-Type": "application/json" } }
    );
  } catch (err) {
    return new Response(JSON.stringify({ error: String(err) }), {
      status: 500,
      headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  }
});
