import type { Metadata } from "next";
import { VenueSetup } from "@/components/admin/VenueSetup";

export const metadata: Metadata = { title: "Venue setup" };

export default function Page() {
  return <VenueSetup />;
}
