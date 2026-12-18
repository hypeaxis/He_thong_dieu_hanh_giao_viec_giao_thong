'use client';

import { useEffect } from 'react';
import { useRouter } from 'next/navigation';
import { useSession } from '@/lib/session';

export default function Home() {
  const { user } = useSession();
  const router = useRouter();
  useEffect(() => {
    router.replace(!user ? '/login' : user.role === 'CD' ? '/tickets?status=WAITING_CD' : '/dashboard');
  }, [user, router]);
  return null;
}
