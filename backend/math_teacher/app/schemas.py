from __future__ import annotations

from typing import Literal

from pydantic import BaseModel, Field

Lang = Literal["en", "kn"]


class Context(BaseModel):
    """Previous successful answer, so follow-ups like 'add 2 more' work.

    The server re-evaluates `expression`; the client's idea of the result is not trusted.
    """
    expression: str = Field(max_length=40)


class AskRequest(BaseModel):
    text: str = Field(min_length=1, max_length=200)
    language: Lang
    context: Context | None = None


class AskResponse(BaseModel):
    kind: Literal["answer", "number", "redirect", "limit", "error"]
    language: Lang
    spoken_text: str
    answer_text: str = ""
    expression: str | None = None
    result: int | None = None
    remainder: int | None = None
    steps: list[str] = []
    context: Context | None = None
    source: str = "rules"
