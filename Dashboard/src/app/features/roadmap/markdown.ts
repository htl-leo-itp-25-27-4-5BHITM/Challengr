import { Pipe, PipeTransform } from '@angular/core';
import { marked } from 'marked';

/** Markdown → HTML für [innerHTML]; Angular entfernt dabei Skripte und Event-Attribute. */
@Pipe({ name: 'md', standalone: false })
export class MarkdownPipe implements PipeTransform {
  transform(text: string | null | undefined): string {
    return text ? (marked.parse(text, { async: false, gfm: true }) as string) : '';
  }
}
