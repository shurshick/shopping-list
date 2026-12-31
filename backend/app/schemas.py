from datetime import datetime

from typing import Annotated
from pydantic import ConfigDict, StringConstraints
from pydantic import BaseModel, EmailStr, Field


class AuthRequest(BaseModel):
    email: EmailStr
    password: str = Field(min_length=6, max_length=128)


class TokenResponse(BaseModel):
    access_token: str
    refresh_token: str | None = None
    token_type: str = "bearer"


class RefreshTokenRequest(BaseModel):
    refresh_token: str = Field(min_length=20, max_length=4096)


class PublicServerConfig(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    app_name: str
    external_url: str
    allow_registration: bool
    setup_completed: bool


ListName = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=120)]
ItemName = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=180)]


class ListCreate(BaseModel):
    name: ListName
    client_operation_id: str | None = Field(default=None, max_length=64)
    temp_id: str | None = Field(default=None, max_length=64)


class ListUpdate(BaseModel):
    name: ListName


class ItemCreate(BaseModel):
    name: ItemName
    quantity: str = Field(default="", max_length=80)
    is_checked: bool = False
    client_operation_id: str | None = Field(default=None, max_length=64)
    temp_id: str | None = Field(default=None, max_length=64)


class ItemUpdate(BaseModel):
    name: ItemName | None = None
    quantity: str | None = Field(default=None, max_length=80)
    is_checked: bool | None = None


class ShareRequest(BaseModel):
    email: EmailStr


class ListMemberResponse(BaseModel):
    id: int
    email: EmailStr
    is_owner: bool


class MembersResponse(BaseModel):
    members: list[ListMemberResponse]


class ActivityLogResponse(BaseModel):
    id: int
    list_id: int | None
    user_id: int | None
    user_email: EmailStr | None = None
    action: str
    item_id: int | None
    item_name: str
    details: str
    created_at: datetime


class ActivityResponse(BaseModel):
    events: list[ActivityLogResponse]


class HealthResponse(BaseModel):
    status: str
    version: str
    database: str
    migration: str | None
    server_time: datetime


class AdminStatusResponse(BaseModel):
    version: str
    database: str
    migration: str | None
    server_time: datetime
    users_count: int
    lists_count: int
    items_count: int
    checked_items_count: int
    activity_events_count: int
    invites_active_count: int
    pending_invites_count: int
    invite_token_hours: int
    app_name: str
    external_url: str
    allow_registration: bool
    setup_completed: bool


class InviteResponse(BaseModel):
    token: str
    url: str
    app_url: str
    expires_at: datetime | None = None


class SyncItem(BaseModel):
    id: int
    name: str
    quantity: str
    is_checked: bool
    updated_at: datetime


class SyncList(BaseModel):
    id: int
    name: str
    owner_id: int
    updated_at: datetime
    items: list[SyncItem]


class SyncResponse(BaseModel):
    lists: list[SyncList]
