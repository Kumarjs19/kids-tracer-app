# Story check

Looks over the reading stories with two open models from Hugging Face and a few plain rules, and writes a spreadsheet for a teacher. It never changes a story and never approves one.

    pip install torch transformers openpyxl
    python check.py ../../app/src/main/assets report.xlsx

It is a tool for development only. The app does not contain these models. The sheet "How good are the checks" shows how many mistakes made on purpose each check found, and how often it flagged the real stories.
