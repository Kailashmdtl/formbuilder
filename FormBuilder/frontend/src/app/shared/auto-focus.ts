import { Directive, ElementRef, afterNextRender, inject } from '@angular/core';

/** Focuses the element as soon as it is rendered (the native autofocus attribute does not work for dialogs). */
@Directive({ selector: '[appAutoFocus]' })
export class AutoFocus {
  constructor() {
    const el = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
    afterNextRender(() => el.focus());
  }
}
