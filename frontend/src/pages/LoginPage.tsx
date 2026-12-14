import { useState, type FormEvent } from "react";
import { Alert, Box, Button, Card, CardContent, TextField, Typography } from "@mui/material";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../context/AuthContext";

export default function LoginPage() {
  const { signIn } = useAuth();
  const navigate = useNavigate();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  const submit = async (event: FormEvent) => {
    event.preventDefault(); setError(""); setBusy(true);
    try { await signIn(email, password); navigate("/", { replace: true }); }
    catch (err: unknown) {
      const message = (err as { response?: { data?: { message?: string } }; message?: string })?.response?.data?.message
        || (err as { message?: string })?.message || "Unable to sign in.";
      setError(message);
    } finally { setBusy(false); }
  };

  return (
    <Box sx={{ minHeight: "100vh", display: "grid", placeItems: "center", p: 2, background: "linear-gradient(135deg,#eaf2f8 0%,#f7fafc 55%,#e7f3f2 100%)" }}>
      <Card sx={{ width: "100%", maxWidth: 430, boxShadow: "0 18px 55px rgba(23,55,78,.12)" }}>
        <CardContent sx={{ p: { xs: 3, sm: 4 } }}>
          <Box sx={{ display: "flex", alignItems: "center", gap: 1.5, mb: 3 }}>
            <Box sx={{ width: 46, height: 46, borderRadius: 2, bgcolor: "primary.main", color: "white", display: "grid", placeItems: "center", fontSize: 24, fontWeight: 800 }}>M</Box>
            <Box><Typography variant="h5">MedAxis</Typography><Typography variant="caption" color="text.secondary">Hospital Information System</Typography></Box>
          </Box>
          <Typography variant="h5" gutterBottom>Welcome back</Typography>
          <Typography color="text.secondary" sx={{ mb: 3 }}>Sign in to continue to your workspace.</Typography>
          {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}
          <Box component="form" onSubmit={submit}>
            <TextField label="Email address" type="email" value={email} onChange={e => setEmail(e.target.value)} fullWidth required autoComplete="username" sx={{ mb: 2 }} />
            <TextField label="Password" type="password" value={password} onChange={e => setPassword(e.target.value)} fullWidth required autoComplete="current-password" sx={{ mb: 2.5 }} />
            <Button type="submit" fullWidth variant="contained" size="large" disabled={busy}>{busy ? "Signing in..." : "Sign in"}</Button>
          </Box>
        </CardContent>
      </Card>
    </Box>
  );
}