import type { Metadata } from "next";
import { RegisterForm } from "@/components/auth/register-form";

export const metadata: Metadata = { title: "Register · Raumplaner" };

export default function RegisterPage() {
  return (
    <main className="mx-auto w-full max-w-sm px-6 py-16">
      <h1 className="mb-6 text-2xl font-semibold tracking-tight">Create an account</h1>
      <RegisterForm />
    </main>
  );
}
