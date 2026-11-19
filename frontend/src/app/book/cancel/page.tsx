import type { Metadata } from "next";
import { Suspense } from "react";
import { ManageBooking } from "@/components/booking/ManageBooking";

export const metadata: Metadata = { title: "Manage your booking" };

export default function CancelPage() {
  return (
    <Suspense>
      <ManageBooking />
    </Suspense>
  );
}
