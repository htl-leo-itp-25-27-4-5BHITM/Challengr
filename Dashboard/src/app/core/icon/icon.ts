import { Component, Input } from '@angular/core';

/** Linien-Symbole im einheitlichen Stil (1,75 px Strich, Farbe = Textfarbe) statt Emojis. */
@Component({
  selector: 'app-icon',
  standalone: false,
  template: `
    <svg [attr.width]="size" [attr.height]="size" viewBox="0 0 24 24" fill="none" stroke="currentColor"
         stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
      @switch (name) {
        @case ('overview') { <path d="M4 20V10M10 20V4M16 20v-7M22 20H2"/> }
        @case ('users') { <circle cx="9" cy="8" r="3.5"/><path d="M2.5 20c.6-3.6 3.2-5.5 6.5-5.5s5.9 1.9 6.5 5.5"/><path d="M16 4.6a3.5 3.5 0 0 1 0 6.8M18.5 14.8c1.7.8 2.8 2.5 3 5.2"/> }
        @case ('flag') { <path d="M5 21V4M5 4h11l-2 4 2 4H5"/> }
        @case ('message') { <path d="M4 5h16v11H9l-5 4z"/> }
        @case ('trophy') { <path d="M8 4h8v5a4 4 0 0 1-8 0zM8 6H4.5a3 3 0 0 0 3.6 4M16 6h3.5a3 3 0 0 1-3.6 4M12 13v4M8.5 20h7M10 17h4"/> }
        @case ('database') { <ellipse cx="12" cy="5.5" rx="7" ry="2.5"/><path d="M5 5.5v13c0 1.4 3.1 2.5 7 2.5s7-1.1 7-2.5v-13M5 12c0 1.4 3.1 2.5 7 2.5s7-1.1 7-2.5"/> }
        @case ('refresh') { <path d="M20 12a8 8 0 1 1-2.3-5.7M20 4v4.5h-4.5"/> }
        @case ('check') { <path d="M5 12.5l4.5 4.5L19 7.5"/> }
        @case ('alert') { <path d="M12 4l9 16H3zM12 10v4M12 17.2v.1"/> }
        @case ('crash') { <path d="M13 3L5 13.5h6L10 21l9-11h-6z"/> }
        @case ('user') { <circle cx="12" cy="8" r="3.5"/><path d="M5 20c.7-3.6 3.4-5.5 7-5.5s6.3 1.9 7 5.5"/> }
        @case ('phone') { <rect x="7" y="2.5" width="10" height="19" rx="2.5"/><path d="M11 18.5h2"/> }
        @case ('package') { <path d="M3.5 7.5L12 3l8.5 4.5v9L12 21l-8.5-4.5zM3.5 7.5L12 12l8.5-4.5M12 12v9"/> }
        @case ('battle') { <path d="M4 4l8.5 8.5M14 14l6 6M4 4h3v3M17.5 15.5l3-3M15.5 17.5l-3 3M20 4l-8.5 8.5M10 14l-6 6M20 4h-3v3M6.5 15.5l-3-3M8.5 17.5l3 3"/> }
        @case ('quiz') { <circle cx="12" cy="12" r="9"/><path d="M9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.7.3-1 .9-1 1.6v.6M12 17.2v.1"/> }
        @case ('calendar') { <rect x="3.5" y="5" width="17" height="15" rx="2"/><path d="M3.5 10h17M8 3v4M16 3v4"/> }
        @case ('pin') { <path d="M12 21s-6.5-6-6.5-11a6.5 6.5 0 0 1 13 0c0 5-6.5 11-6.5 11z"/><circle cx="12" cy="10" r="2.3"/> }
        @case ('roadmap') { <path d="M3 4v16M7 6.5h8M10 12h10M7 17.5h6"/> }
        @case ('pulse') { <path d="M3 12h4l2.5-6 4 12 2.5-6H21"/> }
        @case ('menu') { <path d="M4 7h16M4 12h16M4 17h16"/> }
        @case ('close') { <path d="M6 6l12 12M18 6L6 18"/> }
        @case ('search') { <circle cx="11" cy="11" r="6.5"/><path d="M16 16l4.5 4.5"/> }
        @case ('doc') { <path d="M6 3h8l4 4v14H6zM14 3v4h4M9 12h6M9 16h6"/> }
        @case ('upload') { <path d="M12 16V4M7 9l5-5 5 5M4 16v4h16v-4"/> }
        @case ('download') { <path d="M12 4v12M7 11l5 5 5-5M4 16v4h16v-4"/> }
        @case ('external') { <path d="M14 4h6v6M20 4l-9 9M18 14v6H4V6h6"/> }
        @case ('timeline') { <path d="M3 5h9M7 12h11M5 19h8"/><path d="M3 3v18" opacity=".5"/> }
        @case ('board') { <rect x="3" y="4" width="5" height="16" rx="1.5"/><rect x="10" y="4" width="5" height="11" rx="1.5"/><rect x="17" y="4" width="4" height="7" rx="1.5"/> }
        @case ('history') { <path d="M3.5 12a8.5 8.5 0 1 0 2.5-6M3 3.5V8h4.5"/><path d="M12 7.5V12l3 2"/> }
        @case ('filter') { <path d="M4 5h16l-6 7.5V19l-4-2v-4.5z"/> }
        @case ('commit') { <circle cx="12" cy="12" r="3.5"/><path d="M3 12h5.5M15.5 12H21"/> }
        @case ('edit') { <path d="M4 20h4L19 9l-4-4L4 16zM13.5 6.5l4 4"/> }
        @case ('logout') { <path d="M14 4H6v16h8M10 12h11M17 8l4 4-4 4"/> }
        @default { <circle cx="12" cy="12" r="2"/> }
      }
    </svg>
  `,
  styles: [':host { display: inline-flex; flex: none; }'],
})
export class Icon {
  @Input() name = '';
  @Input() size = 18;
}
