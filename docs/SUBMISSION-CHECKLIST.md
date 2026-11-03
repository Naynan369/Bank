# Course submission and oral-exam checklist

This is a preparation list, not evidence that the course requirements have been fulfilled.

## Project and demonstration

- Confirm the instructor's proposal acknowledgment is saved in the original email thread.
- On the device you will bring to the exam, install JDK 22 or later and Maven 3.9 or later.
- While online, run `mvn clean package` in the project folder. Check that all tests pass and the standalone JAR starts.
- Open the folder as a Maven project in NetBeans or another IDE and run the `javafx:run` goal.
- On a macOS desktop, run the repeatable JavaFX check after packaging: `java --enable-native-access=ALL-UNNAMED -cp target/test-classes:target/bank-simulation-1.0.0-standalone.jar com.banksim.ui.UiSmokeLauncher`. Check for `UI_SMOKE_PASSED`. Run this from a normal terminal with display access.
- Demonstrate at least one complete run, a rejected request, an inter-bank transfer, a saved and loaded custom scenario, the staffing comparison, and the CSV report export.
- Keep the source, `pom.xml`, scenarios, user guide, and project report together in the delivered folder.
- If you claim that outputs match a real branch, follow `docs/VALIDATION-PLAN.md` with observed anonymous data and include the comparison results. The repository currently contains no observed dataset.

## Your own course requirements

- Document the required work hours per student with dates and work performed.
- Review the instructor's no-LLM and independence rules. These AI-assisted revisions are not evidence of independent authorship; follow the instructor's policy before submission.
- Be able to explain every class, method, event, and accounting rule, including why each interface and subtype exists.
- Practice changing a queue rule or transaction during a timed code walkthrough.
- Bring your own device and verify the project launches without network access.
- Deliver the project and report at least five working days before the exam, as directed in the later instructor message.
- Use only your institutional email address, copy any team members, and keep the same email thread for future course messages.
