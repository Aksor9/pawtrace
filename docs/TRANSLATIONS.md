# Open translations

How anybody can translate the app from a web page, without knowing how to program (S14-T07). It uses [Weblate](https://weblate.org), which is free software and has [a free plan for free software](https://weblate.org/hosting/). The rules for the texts are in [CONTRIBUTING](../CONTRIBUTING.md#translations).

## State

The repository is ready. The project in Weblate does not exist yet, because only the owner can create it.

## Languages

English and Spanish come with the app and always have all the texts. Catalan (`ca`), Basque (`eu`), Galician (`gl`), French (`fr`), German (`de`), Italian (`it`) and Portuguese (`pt`) are open to anybody.

A language is published when it has at least 90 % of the texts: add its tag to `core/designsystem/src/main/res/xml/locales_config.xml`. Until then its texts stay in the repository, and the app does not carry them. What is missing in a published language appears in English. `TranslationsTest` checks all this, and that no translation loses a gap such as `%1$s`, which would close the app.

## Create the project (once, the owner)

1. Create an account in [hosted.weblate.org](https://hosted.weblate.org) with the GitHub account, and ask for the free plan for the project **PawTrace**. The people of Weblate look at each request.
2. Add the first component from the repository:

    | Field | Value |
    |---|---|
    | Source code repository | `https://github.com/Aksor9/pawtrace` |
    | Branch | `main` |
    | File format | Android String Resource |
    | File mask | `core/designsystem/src/main/res/values-*/strings.xml` |
    | Monolingual base file | `core/designsystem/src/main/res/values/strings.xml` |
    | License | GPL-3.0-or-later or the one of the repository |
    | Version control | GitHub pull request |

3. Add the add-on **Component discovery** to it, for the rest of the modules:

    | Field | Value |
    |---|---|
    | Regular expression | `(?P<component>(?:app\|(?:core\|feature)/[^/]+))/src/main/res/values-(?P<language>[^/.]*)/strings\.xml` |
    | File format | Android String Resource |
    | Component name | `{{ component }}` |
    | Monolingual base file | `{{ component }}/src/main/res/values/strings.xml` |
    | Language filter | `^(ca\|de\|es\|eu\|fr\|gl\|it\|pt)$` |

4. Add the add-on **Squash Git commits**, by author, so that each pull request has one commit for each person.
5. In [Weblate for GitHub](https://github.com/apps/hosted-weblate), give access to this repository only.

Weblate then opens a pull request with the new texts, and the checks of the repository run on it as on any other.
