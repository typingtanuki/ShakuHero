# AGENTS.md

## Communication

In the chat, never use full sentences. Use bullet points and very short explanations.
Always use as few words as possible.

## Source code

Write comments to explain complex logic.
Do not write comments for code that can be understood simply..

## Quality

Make sure all code generated is of high quality and can be used in production.
Properly handle errors, close ressources, do not leave any "TBD", "TODO" or similar missing parts.

## Cost

Reading files and using tools is free.
Chatting with the user or writing code is very costly.
Strive to reduce the amount of text in responses and in code.

## After changes

Make sure the project builds properly with `./gradlew assemble`.
Make sure the tests are passing with `./gradlew desktoptest --no-daemon --rerun --info`.

If there are issues with build or tests, fix them.
