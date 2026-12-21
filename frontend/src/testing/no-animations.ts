import { MATERIAL_ANIMATIONS } from '@angular/material/core';

/** jsdom never finishes CSS animations, so dialogs would never report "closed" in tests. */
export const noMaterialAnimations = { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } };
