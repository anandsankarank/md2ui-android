package com.amdui.sample

object SampleData {

    val albumSample = """
# Family Album Collection

    @members([
      {"id": "filterJohn", "name": "John"},
      {"id": "filterJane", "name": "Jane"},
      {"id": "filterAlex", "name": "Alex"},
      {"id": "filterSam", "name": "Sam"}
    ])

    ::: card
    ::: flow

    !!! allAction
    trigger: set:albumFilter=filterJohn,filterJane,filterAlex,filterSam
    style: secondary
    ---
    **All**
    !!!

    ~~~ members as member
    ??? {{member.id}}
    typeOf: selections
    group: albumFilter
    style: card
    ---
    **{{member.name}}**
    ???
    ~~~
    :::
    :::

    @albums([
      {
        "title": "Abbey Road",
        "desc": "Classic 1969 rock album.",
        "lovedBy": ["filterJohn", "filterJane"],
        "lock": 1
      },
      {
        "title": "Dark Side of the Moon",
        "desc": "Psychedelic rock masterpiece.",
        "lovedBy": ["filterAlex", "filterSam"],
        "lock": 2
      },
      {
        "title": "Rumours",
        "desc": "Emotional 1977 pop-rock.",
        "lovedBy": ["filterJohn", "filterSam"],
        "lock": 3
      },
      {
        "title": "Thriller",
        "desc": "The best-selling album ever.",
        "lovedBy": ["filterJane", "filterAlex"],
        "lock": 4
      },
      {
        "title": "Back in Black",
        "desc": "Hard rock anthem collection.",
        "lovedBy": ["filterJohn", "filterJane", "filterAlex", "filterSam"],
        "lock": 5
      },
      {
        "title": "Nevermind",
        "desc": "Grunge defining record of the 90s.",
        "lovedBy": ["filterJohn"],
        "lock": 6
      }
    ])

    ||| albumFilter
    ::: grid (columns: 2)

    ~~~ albums as album
    ::: card
    ### {{album.title}}
    {{album.desc}}
    :::
    ~~~

    :::
    else:
    ::: neutralCard
    ### No Albums Selected
    Select at least one family member above to view their favorite albums.
    :::
    |||

    @albumFilter([filterJohn, filterJane, filterAlex, filterSam])
    """.trimIndent()

    val dashboardSample = """
# Cloud Analytics Dashboard {+18.4%}

::: auto
::: positiveCard
### Active Users {+12.5%}
Total daily active accounts: **48,290**
:::
::: neutralCard
### Server Load {-3.1%}
Average response time: **42ms**
:::
:::

::: card
### Performance Summary
| Region | Traffic | Latency | Status |
| :--- | :---: | :---: | ---: |
| North America | 45% | 18ms | Optimal |
| Europe | 32% | 24ms | Optimal |
| Asia Pacific | 23% | 48ms | Good |
:::

::: flow
!!! refreshAction
trigger: action:refresh
style: primary
---
Refresh Metrics
!!!

!!! exportAction
trigger: action:export
style: outline
---
Export PDF
!!!
:::
    """.trimIndent()

    val formsSample = """
# Account Registration

::: card
::: column

??? fullName
typeOf: text
label: Full Name
placeholder: Jane Doe
isRequired: true
???

??? email
typeOf: email
label: Email Address
placeholder: jane@example.com
isRequired: true
???

??? notifications
typeOf: toggle
label: Enable Push Notifications
???

::: flow
!!! submitForm
trigger: submit:register
style: primary
full: true
---
Complete Registration
!!!
:::

:::
:::
    """.trimIndent()
}
