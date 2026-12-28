# Warnings that are read once

Opened 2026-12-28, after six notifications in one night about the same battery. [Implementation and checks](implementation.md)

## Outcome

The owner hears about each warning once, by day, and sees in the app what is unread. The rules of the owner and the table are in [Home Automation](https://github.com/HomeSmartMesh/home-automation/blob/main/alerts/README.md).

## In the app

- A dot on **Health** while a warning is unread, like the one for an app update. It leads to the list, and showing the list marks the warnings as read.
- While the app is open, the dot is all that happens.
- The Batteries page follows the Home API, which now decides what needs attention.

## Exit checks

- The dot appears and goes on the owner's phone.
- The first real warning arrives once, between 9:00 and 21:00.
