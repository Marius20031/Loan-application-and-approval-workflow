import { Component } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

/** The frame around the pages for people who are not signed in: the brand on the left, a form on the right. */
@Component({
  imports: [MatIconModule],
  selector: 'app-auth-page',
  styleUrl: './auth-page.css',
  templateUrl: './auth-page.html',
})
export class AuthPage {}
