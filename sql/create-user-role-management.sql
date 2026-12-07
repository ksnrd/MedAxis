-- MedAxis User & Role Management
-- Run in Supabase SQL Editor after deploying the matching frontend.
-- Creates staff role assignments and secure RPCs for administrators.
-- Existing Supabase Auth accounts are managed here; this does not create login accounts.

CREATE TABLE IF NOT EXISTS public.medaxis_user_roles (
    user_id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    role TEXT NOT NULL CHECK (role IN ('Administrator','Doctor','Receptionist','Nurse')),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    assigned_by UUID REFERENCES auth.users(id) ON DELETE SET NULL,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE public.medaxis_user_roles ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.medaxis_user_roles FROM anon, authenticated;
GRANT SELECT ON public.medaxis_user_roles TO authenticated;

CREATE OR REPLACE FUNCTION public.has_medaxis_role(required_role TEXT DEFAULT NULL)
RETURNS BOOLEAN LANGUAGE sql STABLE SECURITY DEFINER
SET search_path = public, auth
AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.medaxis_user_roles r
        WHERE r.user_id = auth.uid()
          AND r.is_active = TRUE
          AND (required_role IS NULL OR r.role = required_role)
    );
$$;

REVOKE ALL ON FUNCTION public.has_medaxis_role(TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.has_medaxis_role(TEXT) TO authenticated;

DROP POLICY IF EXISTS "Users can read own role or administrators can read all" ON public.medaxis_user_roles;
CREATE POLICY "Users can read own role or administrators can read all"
ON public.medaxis_user_roles FOR SELECT TO authenticated
USING (user_id = auth.uid() OR public.has_medaxis_role('Administrator'));

CREATE OR REPLACE FUNCTION public.get_medaxis_staff()
RETURNS TABLE (user_id UUID, email TEXT, role TEXT, is_active BOOLEAN, created_at TIMESTAMPTZ)
LANGUAGE plpgsql SECURITY DEFINER
SET search_path = public, auth
AS $$
BEGIN
    IF NOT public.has_medaxis_role('Administrator') THEN
        RAISE EXCEPTION 'Administrator access required';
    END IF;
    RETURN QUERY
    SELECT u.id, u.email::TEXT, r.role, COALESCE(r.is_active, FALSE), u.created_at
    FROM auth.users u
    LEFT JOIN public.medaxis_user_roles r ON r.user_id = u.id
    ORDER BY u.created_at DESC;
END;
$$;

CREATE OR REPLACE FUNCTION public.set_medaxis_user_role(
    target_user_id UUID, target_role TEXT, target_active BOOLEAN DEFAULT TRUE
)
RETURNS VOID LANGUAGE plpgsql SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE admin_count INTEGER; current_role TEXT;
BEGIN
    IF NOT public.has_medaxis_role('Administrator') THEN
        RAISE EXCEPTION 'Administrator access required';
    END IF;
    IF target_role NOT IN ('Administrator','Doctor','Receptionist','Nurse') THEN
        RAISE EXCEPTION 'Invalid role';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM auth.users u WHERE u.id = target_user_id) THEN
        RAISE EXCEPTION 'Staff account not found';
    END IF;
    SELECT r.role INTO current_role FROM public.medaxis_user_roles r
    WHERE r.user_id = target_user_id AND r.is_active = TRUE;
    IF current_role = 'Administrator'
       AND (target_role <> 'Administrator' OR target_active = FALSE) THEN
        SELECT COUNT(*) INTO admin_count FROM public.medaxis_user_roles r
        WHERE r.role = 'Administrator' AND r.is_active = TRUE;
        IF admin_count <= 1 THEN
            RAISE EXCEPTION 'The last active Administrator cannot be demoted or deactivated';
        END IF;
    END IF;
    INSERT INTO public.medaxis_user_roles(user_id, role, is_active, assigned_by, assigned_at, updated_at)
    VALUES (target_user_id, target_role, target_active, auth.uid(), NOW(), NOW())
    ON CONFLICT (user_id) DO UPDATE
    SET role = EXCLUDED.role, is_active = EXCLUDED.is_active,
        assigned_by = auth.uid(), updated_at = NOW();
END;
$$;

REVOKE ALL ON FUNCTION public.get_medaxis_staff() FROM PUBLIC;
REVOKE ALL ON FUNCTION public.set_medaxis_user_role(UUID, TEXT, BOOLEAN) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.get_medaxis_staff() TO authenticated;
GRANT EXECUTE ON FUNCTION public.set_medaxis_user_role(UUID, TEXT, BOOLEAN) TO authenticated;

INSERT INTO public.medaxis_user_roles(user_id, role, is_active)
SELECT id, 'Administrator', TRUE FROM auth.users
WHERE LOWER(email) = LOWER('ksainikhil2310@gmail.com')
ON CONFLICT (user_id) DO UPDATE
SET role = 'Administrator', is_active = TRUE, updated_at = NOW();

CREATE OR REPLACE FUNCTION public.medaxis_bootstrap_first_admin()
RETURNS TRIGGER LANGUAGE plpgsql SECURITY DEFINER
SET search_path = public, auth
AS $$
BEGIN
    IF LOWER(NEW.email) = LOWER('ksainikhil2310@gmail.com') THEN
        INSERT INTO public.medaxis_user_roles(user_id, role, is_active)
        VALUES (NEW.id, 'Administrator', TRUE)
        ON CONFLICT (user_id) DO UPDATE
        SET role = 'Administrator', is_active = TRUE, updated_at = NOW();
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS medaxis_bootstrap_first_admin ON auth.users;
CREATE TRIGGER medaxis_bootstrap_first_admin
AFTER INSERT ON auth.users
FOR EACH ROW EXECUTE FUNCTION public.medaxis_bootstrap_first_admin();

-- Existing clinical tables still require table-specific RLS policies before production use.
