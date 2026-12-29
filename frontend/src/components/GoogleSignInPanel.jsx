import useActionGuard from "../hooks/useActionGuard";
import { Button } from "./ui/button";
import { Input } from "./ui/field";
import { useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../context/auth";
import { apiJson, loginHeaders } from "../services/api";
import { PrivacyNotice, RememberSession, TermsAcceptance } from "./AccountChoices";
import { queueWelcomeTour } from "../utils/onboarding";
import { validateUsername } from "../utils/registrationValidation";
import useRegistrationAvailability from "../hooks/useRegistrationAvailability";
import GoogleIdentityButton from "./GoogleIdentityButton";

export default function GoogleSignInPanel({ onRegistrationChange, remember, onRemember, fromRegister }) {
  const { guard, isActive } = useActionGuard();
  const { refresh } = useAuth();
  const navigate = useNavigate();
  const [pending, setPending] = useState(null);
  const [username, setUsername] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [termsAccepted, setTermsAccepted] = useState(false);
  const usernameRef = useRef(null);
  useEffect(() => { if (pending) usernameRef.current?.focus(); }, [pending]);
  const normalized = username.trim();
  const validation = validateUsername(normalized);
  const availability = useRegistrationAvailability("username", pending ? normalized : "", validation);

  const finish = async (result) => {
    if (!result.username) throw new Error("No se pudo abrir la sesión. Vuelve a intentarlo.");
    try { localStorage.setItem("fuelytics:sidebar-mode", "collapsed"); } catch { /* Appearance must not block sign-in. */ }
    await refresh(true);
    navigate("/dashboard", { replace: true });
  };

  const authenticate = guard(async (proof) => {
    const result = await apiJson("/api/auth/google/login", { method: "POST", headers: loginHeaders(remember), body: proof });
    if (!isActive()) return;
    if (result.registrationRequired) {
      setPending(result);
      onRegistrationChange?.(true);
    }
    else await finish(result);
  });

  const register = guard(async (event) => {
    event.preventDefault();
    if (busy || !termsAccepted || validation || availability.error || availability.status === "checking") return;
    setBusy(true);
    setError("");
    try {
      const result = await apiJson("/api/auth/google/register", {
        method: "POST", headers: loginHeaders(remember),
        body: { registrationToken: pending.registrationToken, username: normalized, termsAccepted },
      });
      queueWelcomeTour(result.username);
      if (!isActive()) return;
      await finish(result);
    } catch (error) {
      if (!isActive()) return;
      setError(error.message);
    } finally { setBusy(false); }
  });

  const rememberChoice = <RememberSession remember={remember} onChange={onRemember} disabled={busy} />;
  if (!pending) return (
    <GoogleIdentityButton onVerified={authenticate} separator>
      {fromRegister ? rememberChoice : null}
    </GoogleIdentityButton>
  );
  return (
    <form aria-busy={busy} onSubmit={register} className="fl-google-completion">
      <h3 className="font-semibold text-white">Completa tu cuenta de Google</h3>
      <p className="break-all text-sm text-slate-400">{pending.email}</p>
      <p className="text-sm text-slate-400">Elige tu nombre de usuario. Tu perfil empezará como privado y podrás cambiarlo en Ajustes.</p>
      <PrivacyNotice />
      <label className="block text-sm text-slate-300">Nombre de usuario
        <Input ref={usernameRef} autoComplete="username" required minLength={3} maxLength={15} disabled={busy} value={username} onChange={(event) => { setUsername(event.target.value); setError(""); }} className="mt-2" />
      </label>
      {error || (username && validation) || availability.error || availability.warning ? <p role={error ? "alert" : "status"} className="text-sm text-rose-300">{error || validation || availability.error || availability.warning}</p> : null}
      <TermsAcceptance accepted={termsAccepted} onChange={setTermsAccepted} disabled={busy} />
      {rememberChoice}
      <div className="flex flex-wrap gap-3">
        <Button pending={busy} pendingLabel="Creando cuenta…" disabled={busy || !termsAccepted || !!validation || !!availability.error || availability.status === "checking"} className="h-auto min-h-11 whitespace-normal py-2.5">Crear cuenta con Google</Button>
        <Button type="button" disabled={busy} onClick={() => { setPending(null); setTermsAccepted(false); setUsername(""); setError(""); onRegistrationChange?.(false); }} variant="ghost">Usar otra cuenta</Button>
      </div>
    </form>
  );
}
