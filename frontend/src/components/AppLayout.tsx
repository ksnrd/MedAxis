import { useState } from "react";
import { NavLink, Outlet, useNavigate } from "react-router-dom";
import {
  AppBar, Avatar, Box, Divider, Drawer, IconButton, List, ListItemButton,
  ListItemIcon, ListItemText, Toolbar, Typography, Button
} from "@mui/material";
import {
  HomeOutlined, DashboardOutlined, EventOutlined, PeopleOutline,
  MedicalServicesOutlined, ReceiptLongOutlined, LocalPharmacyOutlined,
  AdminPanelSettingsOutlined, Menu as MenuIcon, Logout
} from "@mui/icons-material";
import { useAuth } from "../context/AuthContext";
import type { MedAxisRole } from "../types/auth";

const drawerWidth = 258;
const items = [
  { label: "Home", path: "/", icon: <HomeOutlined />, roles: ["Administrator", "Doctor", "Receptionist", "Nurse"] },
  { label: "Dashboard", path: "/dashboard", icon: <DashboardOutlined />, roles: ["Administrator", "Doctor", "Receptionist", "Nurse"] },
  { label: "Patient Registration", path: "/registration", icon: <PeopleOutline />, roles: ["Administrator", "Receptionist"] },
  { label: "Patient Search", path: "/patients", icon: <PeopleOutline />, roles: ["Administrator", "Doctor", "Receptionist", "Nurse"] },
  { label: "Appointments", path: "/appointments", icon: <EventOutlined />, roles: ["Administrator", "Doctor", "Receptionist"] },
  { label: "Doctor Workbench", path: "/doctor-workbench", icon: <MedicalServicesOutlined />, roles: ["Administrator", "Doctor"] },
  { label: "OP Billing", path: "/op-billing", icon: <ReceiptLongOutlined />, roles: ["Administrator", "Receptionist"] },
  { label: "Pharmacy", path: "/pharmacy", icon: <LocalPharmacyOutlined />, roles: ["Administrator", "Receptionist"] },
  { label: "Admin Masters", path: "/admin", icon: <AdminPanelSettingsOutlined />, roles: ["Administrator"] }
] as const;

export default function AppLayout() {
  const [mobileOpen, setMobileOpen] = useState(false);
  const { user, signOut } = useAuth();
  const navigate = useNavigate();
  const roles = user?.roles ?? [];
  const visibleItems = items.filter(item => item.roles.some(role => roles.includes(role as MedAxisRole)));

  const goHome = () => navigate("/");
  const drawer = (
    <Box sx={{ height: "100%", bgcolor: "background.paper" }}>
      <Box onClick={goHome} role="button" tabIndex={0} onKeyDown={e => { if (e.key === "Enter" || e.key === " ") goHome(); }}
        sx={{ px: 2.5, py: 2.2, display: "flex", alignItems: "center", gap: 1.5, cursor: "pointer" }}>
        <Avatar sx={{ bgcolor: "primary.main", width: 42, height: 42 }}>M</Avatar>
        <Box><Typography fontWeight={800}>MedAxis</Typography><Typography variant="caption" color="text.secondary">Hospital Information System</Typography></Box>
      </Box>
      <Divider />
      <List sx={{ px: 1.2, py: 1.5 }}>
        {visibleItems.map(item => (
          <ListItemButton key={item.path} component={NavLink} to={item.path} end={item.path === "/"}
            onClick={() => setMobileOpen(false)}
            sx={{ borderRadius: 2, mb: .4, "&.active": { bgcolor: "primary.light", color: "primary.dark", "& .MuiListItemIcon-root": { color: "primary.dark" } } }}>
            <ListItemIcon sx={{ minWidth: 38 }}>{item.icon}</ListItemIcon>
            <ListItemText primary={item.label} />
          </ListItemButton>
        ))}
      </List>
    </Box>
  );

  return (
    <Box sx={{ display: "flex", minHeight: "100vh" }}>
      <AppBar position="fixed" color="inherit" elevation={0} sx={{ borderBottom: "1px solid", borderColor: "divider", zIndex: theme => theme.zIndex.drawer + 1 }}>
        <Toolbar>
          <IconButton onClick={() => setMobileOpen(true)} sx={{ display: { md: "none" }, mr: 1 }}><MenuIcon /></IconButton>
          <Box onClick={goHome} role="button" tabIndex={0} onKeyDown={e => { if (e.key === "Enter" || e.key === " ") goHome(); }}
            sx={{ display: "flex", alignItems: "center", gap: 1.2, cursor: "pointer", flexGrow: 1 }}>
            <Avatar sx={{ bgcolor: "primary.main", width: 34, height: 34 }}>M</Avatar>
            <Box><Typography fontWeight={800} lineHeight={1.2}>MedAxis</Typography><Typography variant="caption" color="text.secondary">Hospital Information System</Typography></Box>
          </Box>
          <Typography sx={{ display: { xs: "none", sm: "block" }, mr: 2 }} color="text.secondary" variant="body2">{user?.fullName}</Typography>
          <Button color="inherit" startIcon={<Logout />} onClick={() => { signOut(); navigate("/login"); }}>Sign out</Button>
        </Toolbar>
      </AppBar>
      <Box component="nav" sx={{ width: { md: drawerWidth }, flexShrink: { md: 0 } }}>
        <Drawer variant="temporary" open={mobileOpen} onClose={() => setMobileOpen(false)} ModalProps={{ keepMounted: true }} sx={{ display: { xs: "block", md: "none" }, "& .MuiDrawer-paper": { width: drawerWidth } }}>{drawer}</Drawer>
        <Drawer variant="permanent" open sx={{ display: { xs: "none", md: "block" }, "& .MuiDrawer-paper": { width: drawerWidth, boxSizing: "border-box", top: 64, height: "calc(100% - 64px)", borderRight: "1px solid #e5ebf0" } }}>{drawer}</Drawer>
      </Box>
      <Box component="main" sx={{ flexGrow: 1, p: { xs: 2, md: 3.5 }, mt: "64px", minWidth: 0 }}>
        <Outlet />
      </Box>
    </Box>
  );
}