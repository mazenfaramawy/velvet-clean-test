import type { Metadata } from "next";
import { BookingFlow } from "@/components/booking/BookingFlow";

export const metadata: Metadata = { title: "Book a table" };

export default async function BookPage({ params }: { params: Promise<{ orgSlug: string; venueSlug: string }> }) {
  const { orgSlug, venueSlug } = await params;
  return <BookingFlow orgSlug={orgSlug} venueSlug={venueSlug} />;
}
