import type { Metadata } from "next";
import { Be_Vietnam_Pro } from "next/font/google";
import { Suspense } from "react";
import "./globals.css";
import { SessionProvider } from "@/lib/session";

// Thay tạm font FS PFBeauSansPro của ePass (font thương mại, cần giấy phép VDTC)
const sans = Be_Vietnam_Pro({
  variable: "--font-sans",
  weight: ["400", "500", "600", "700"],
  subsets: ["latin", "vietnamese"],
});

export const metadata: Metadata = {
  title: "Giao việc WO",
  description: "Web quản trị giao việc WO",
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="vi" className={sans.variable}>
      <body>
        <SessionProvider>
          {/* Route động (/tickets/[id]) chưa biết URL lúc build: khung điều hướng đọc usePathname nên phải nằm trong Suspense */}
          <Suspense>{children}</Suspense>
        </SessionProvider>
      </body>
    </html>
  );
}
