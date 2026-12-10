import { serve } from "https://deno.land/std@0.177.0/http/server.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2.45.0";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }

  try {
    const authHeader = req.headers.get("Authorization");
    if (!authHeader) {
      return new Response(JSON.stringify({ error: "Unauthorized" }), {
        status: 401,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const supabaseUrl = Deno.env.get("SUPABASE_URL")!;
    const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
    const fcmServerKey = Deno.env.get("FCM_SERVER_KEY");
    const { billNumber, customerName, grandTotalRupees, sourceDeviceCode } = await req.json();

    const admin = createClient(supabaseUrl, serviceRoleKey);
    const { data: tokens } = await admin
      .from("fcm_tokens")
      .select("token, device_code")
      .neq("device_code", sourceDeviceCode);

    if (!fcmServerKey || !tokens || tokens.length === 0) {
      return new Response(JSON.stringify({ sent: 0, note: "No FCM key or target tokens" }), {
        status: 200,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    let sent = 0;
    for (const row of tokens) {
      const resp = await fetch("https://fcm.googleapis.com/fcm/send", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Authorization: `key=${fcmServerKey}`,
        },
        body: JSON.stringify({
          to: row.token,
          notification: {
            title: `Naya Bill: ${billNumber}`,
            body: `${customerName} — Rs ${grandTotalRupees} (${sourceDeviceCode})`,
          },
          data: { billNumber, sourceDeviceCode },
        }),
      });
      if (resp.ok) sent++;
    }

    return new Response(JSON.stringify({ sent }), {
      status: 200,
      headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  } catch (err) {
    return new Response(JSON.stringify({ error: String(err) }), {
      status: 500,
      headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  }
});
