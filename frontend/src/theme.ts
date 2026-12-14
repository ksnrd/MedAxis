import { createTheme } from "@mui/material/styles";

const theme = createTheme({
  palette: {
    mode: "light",
    primary: { main: "#155b83", dark: "#104563", light: "#e8f2f8" },
    secondary: { main: "#168b83" },
    background: { default: "#f4f7fa", paper: "#ffffff" },
    text: { primary: "#1d2b36", secondary: "#647482" }
  },
  shape: { borderRadius: 10 },
  typography: {
    fontFamily: '"Inter", "Segoe UI", Arial, sans-serif',
    h4: { fontWeight: 750 },
    h5: { fontWeight: 700 },
    h6: { fontWeight: 700 },
    button: { textTransform: "none", fontWeight: 650 }
  },
  components: {
    MuiButton: { styleOverrides: { root: { borderRadius: 9 } } },
    MuiPaper: { styleOverrides: { rounded: { borderRadius: 12 } } }
  }
});

export default theme;