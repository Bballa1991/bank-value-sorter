# Bank Value Sorter

A read-only overlay inside the bank, not a native server bank tab. Shows bank stacks with positive estimated GE prices, sorted by stack or unit value, with pagination. Does not move or withdraw items. Prices are RuneLite estimates.

## Development
Install Eclipse Temurin JDK 11 and Gradle 8.x. Open the project in IntelliJ or run `gradle clean build` followed by `gradle run`. Enable Bank Value Sorter in the development client, open the bank and click Value tab. Click Close value before banking normally. No Gradle wrapper is included.

## Status
The user reports successful compilation and in-game testing of the Java 11 archive. The published revision has not been independently built or tested. The overlay may overlap other plugins. No minimum-value filter or native withdrawal is implemented. Not yet approved for the Plugin Hub.

Licensed under BSD-2-Clause.
