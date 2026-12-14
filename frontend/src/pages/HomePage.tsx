import { Card, CardActionArea, CardContent, Grid, Typography, Box } from "@mui/material";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../context/AuthContext";

const modules = [
  { title: "Ambulatory Care", description: "Patient registration, search, visits and appointments", path: "/patients" },
  { title: "Hospital Accounts", description: "Outpatient billing and account activities", path: "/op-billing" },
  { title: "Pharmacy", description: "Medication master and dispensing workflows", path: "/pharmacy" },
  { title: "Admin", description: "Users, roles and hospital master data", path: "/admin" }
];

export default function HomePage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  return <Box>
    <Typography variant="h4" gutterBottom>Welcome to MedAxis</Typography>
    <Typography color="text.secondary" sx={{ mb: 3 }}>Your hospital workspace. Select a module to continue.</Typography>
    <Grid container spacing={2.5}>
      {modules.map(module => <Grid item xs={12} sm={6} lg={3} key={module.title}>
        <Card variant="outlined" sx={{ height: "100%" }}>
          <CardActionArea onClick={() => navigate(module.path)} sx={{ height: "100%", p: 1 }}>
            <CardContent><Typography variant="h6" gutterBottom>{module.title}</Typography><Typography color="text.secondary" variant="body2">{module.description}</Typography></CardContent>
          </CardActionArea>
        </Card>
      </Grid>)}
    </Grid>
    <Typography variant="caption" color="text.secondary" sx={{ display: "block", mt: 4 }}>Signed in as {user?.fullName}</Typography>
  </Box>;
}