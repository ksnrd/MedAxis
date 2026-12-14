import { Alert, Box, Typography } from "@mui/material";

export default function PlaceholderPage({ title }: { title: string }) {
  return <Box>
    <Typography variant="h4" gutterBottom>{title}</Typography>
    <Alert severity="info">This module will be migrated from the existing MedAxis frontend in a later phase. The current production module remains available during the gradual migration.</Alert>
  </Box>;
}