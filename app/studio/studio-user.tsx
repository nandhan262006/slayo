"use client";

import {
  createContext,
  useCallback,
  useContext,
  useState,
} from "react";

export type Me = {
  id: number;
  email: string;
  studio_name: string;
  is_superadmin: boolean;
  created_at: string;
};

type StudioUserValue = {
  user: Me;
  update: (patch: Partial<Me>) => void;
};

const StudioUserContext = createContext<StudioUserValue | null>(null);

export function StudioUserProvider({
  user: initial,
  children,
}: {
  user: Me;
  children: React.ReactNode;
}) {
  const [user, setUser] = useState<Me>(initial);
  const update = useCallback(
    (patch: Partial<Me>) => setUser((current) => ({ ...current, ...patch })),
    []
  );

  return (
    <StudioUserContext.Provider value={{ user, update }}>
      {children}
    </StudioUserContext.Provider>
  );
}

function useStudioUserContext() {
  const value = useContext(StudioUserContext);
  if (!value) {
    throw new Error("Studio user hooks must be used inside StudioUserProvider");
  }
  return value;
}

export function useStudioUser(): Me {
  return useStudioUserContext().user;
}

export function useStudioUserUpdate() {
  return useStudioUserContext().update;
}
